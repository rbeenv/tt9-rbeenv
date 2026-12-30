/*
 * TT9 Plus language model for the web preview. No dependencies. The logic and the integer arithmetic are the same as in
 * NextWordModel, LmTokenizer, KeyNeighbours, LanguageMix and WordRanker (Java). Works in browsers (window.TT9LM) and in node (require).
 *
 * const es = TT9LM.loadModel(await (await fetch('es.json')).json());
 * es.next('estoy hasta los ', 8)                    -> ['huevos', ...]
 * es.candidates('2272', 'voy a la ', 8, true)       -> ['casa', ...]
 *
 * TT9LM.mix(es, en)                                  -> the same methods, for both languages at once
 *
 * "prevWords" is either the text before the cursor, or an array of words.
 * TT9LM.next(prevWords, k) and TT9LM.candidates(digits, prevWords, k, fuzzy) use the model that was loaded last, or the one
 * that was given to TT9LM.use(model).
 */
(function (root) {
	'use strict';

	const START = 1, COMMA = 2, OPEN_QUESTION = 3, OPEN_EXCLAMATION = 4, NUMBER = 5, NAME = 6, FIRST_WORD = 7;
	const MAX_CONTEXT = 3, BACKOFF_OFFSET = 32, MAX_DIGITS = 16;
	const MAX_FUZZY = 4, MIN_FUZZY_LENGTH = 3, MAX_COMPLETIONS = 5;
	const UNKNOWN_WORD_COST = 288, COMPLETION_COST = 24, LETTER_COST = 140, OTHER_CASE_COST = 24, SIDE_SLIP_COST = 80, DIAGONAL_SLIP_COST = 104;

	const MAX_OTHER_LANGUAGE = 4, PRIMARY_LANGUAGE = 0.9, SWITCH = 0.03, NEXT_WORD_PENALTY = 2;

	const LETTER = /^\p{L}$/u, DIGIT = /^\p{Nd}$/u, SPACE = /^\s$/u;
	const isLetter = c => c !== undefined && LETTER.test(c);
	const isDigit = c => c !== undefined && DIGIT.test(c);
	const isJoiner = c => c === "'" || c === '’' || c === '‘' || c === '-';


	function decodeBase64(text) {
		if (typeof atob !== 'function') return new Uint8Array(Buffer.from(text, 'base64'));
		const binary = atob(text), bytes = new Uint8Array(binary.length);
		for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
		return bytes;
	}


	class Model {
		constructor(json) {
			if (json.format !== 'tt9-lm-1') throw new Error('Unknown model format: ' + json.format);
			this.lang = json.lang;
			this.keys = json.keys; // letters of the keys 0-9, in the order they are displayed
			const bytes = decodeBase64(json.model), view = new DataView(bytes.buffer);
			let pos = 0;
			const int = () => { pos += 4; return view.getInt32(pos - 4); };
			const block = n => { pos += n; return bytes.subarray(pos - n, pos); };
			const varints = (data, count) => {
				const out = new Array(count); // may be more than 32 bits, so no bitwise operators
				for (let i = 0, p = 0; i < count; i++) {
					let value = 0, unit = 1, b;
					do { b = data[p++]; value += (b & 127) * unit; unit *= 128; } while (b & 128);
					out[i] = value;
				}
				return out;
			};

			if (int() !== 0x544c4d31) throw new Error('Not a language model');
			const size = int();
			this.words = new TextDecoder().decode(block(int())).split('\n');
			if (this.words.length !== size) throw new Error('Corrupt language model');
			this.flags = block(size);
			this.unigramCosts = block(size); // also the word frequency: probability = exp(-cost / 16)

			this.orders = [null];
			for (let n = 1; n <= MAX_CONTEXT; n++) {
				const contexts = int(), entries = int(), contextBytes = int(), sizeBytes = int();
				const deltas = varints(block(contextBytes), contexts), sizes = varints(block(sizeBytes), contexts);
				const index = new Map(), start = new Int32Array(contexts + 1);
				for (let i = 0, key = 0; i < contexts; i++) {
					key += deltas[i];
					index.set(key, i);
					start[i + 1] = start[i] + sizes[i];
				}
				const backoff = block(contexts), nextBytes = block(entries * 2), next = new Uint16Array(entries);
				for (let i = 0; i < entries; i++) next[i] = nextBytes[2 * i] << 8 | nextBytes[2 * i + 1];
				this.orders.push({index, start, backoff, next, costs: block(entries)});
			}

			this.ids = new Map();
			this.words.forEach((w, i) => { const k = w.toLowerCase(); if (!this.ids.has(k)) this.ids.set(k, i + FIRST_WORD); });

			const digitOf = new Map([["'", '1'], ['-', '1']]);
			this.keys.forEach((letters, key) => { if (key > 1) for (const c of letters.toLowerCase()) digitOf.set(c, String(key)); });
			this.digits = this.words.map(w => { // null = cannot be typed
				let d = '';
				for (const c of w.toLowerCase()) { if (!digitOf.has(c)) return null; d += digitOf.get(c); }
				return d;
			});
			this.extra = new Map(); // dictionary words that are not in the model
			for (const w of (json.extra || '').split(' ').filter(Boolean)) {
				const d = [...w.toLowerCase()].map(c => digitOf.get(c)).join('');
				if (!this.extra.has(d)) this.extra.set(d, []);
				this.extra.get(d).push(w);
			}
			this.bySequence = new Map();
			this.digits.forEach((d, i) => { if (d) { if (!this.bySequence.has(d)) this.bySequence.set(d, []); this.bySequence.get(d).push(i + FIRST_WORD); } });
		}

		getId(word) { return this.ids.get(word.toLowerCase()) || 0; }
		getWord(id) { return this.words[id - FIRST_WORD]; }
		isSuggestible(id) { return !(this.flags[id - FIRST_WORD] & 1); }

		/** LmTokenizer.getContext(). The text must be complete, i.e. it must not begin in the middle of a sentence. */
		getContext(prevWords, costs = null) {
			const text = (Array.isArray(prevWords) ? prevWords.map(w => w + ' ').join('') : prevWords || '').normalize('NFC');
			let ids = [START];
			const add = id => { ids.push(id); if (ids.length > MAX_CONTEXT) ids.shift(); };
			for (let i = 0; i < text.length;) {
				const start = i, c = String.fromCodePoint(text.codePointAt(i)), code = c.codePointAt(0);
				i += c.length;
				if (isLetter(c)) {
					let end = start;
					while (end < text.length && (isLetter(text[end]) || (isJoiner(text[end]) && isLetter(text[end + 1])))) end++;
					if (end > start) i = end;
					const id = this.getId(text.substring(start, i).replace(/[’‘]/g, "'"));
					if (costs) costs.push(id && this.flags[id - FIRST_WORD] & 2 ? -1 : this.getCost(ids, id));
					if (id) add(this.flags[id - FIRST_WORD] & 2 ? NAME : id); else ids = [];
				} else if (isDigit(c)) {
					while (i < text.length && (isLetter(text[i]) || isDigit(text[i]) || text[i] === '_' || (/[.,:]/.test(text[i]) && isDigit(text[i + 1])))) i++;
					add(NUMBER);
				} else if (c === ',') {
					add(COMMA);
				} else if (c === '¿' || c === '¡') {
					if (ids[0] !== START || ids.slice(1).some(id => id !== OPEN_QUESTION && id !== OPEN_EXCLAMATION)) ids = [START];
					add(c === '¿' ? OPEN_QUESTION : OPEN_EXCLAMATION);
				} else if ('.!?…:;\n'.includes(c) || (code > 0x2100 && !SPACE.test(c))) {
					ids = [START];
				}
			}
			return ids;
		}

		/** calls visit(order, position of the context or -1, backoff cost so far) from the longest to the shortest context */
		walk(context, visit) {
			let backoff = 0;
			for (let n = Math.min(context.length, MAX_CONTEXT); n > 0; n--) {
				let key = 0;
				for (let i = 0; i < n; i++) key = key * 65536 + context[context.length - 1 - i];
				const order = this.orders[n], c = order.index.has(key) ? order.index.get(key) : -1;
				if (c < 0) continue;
				if (visit(order, c, backoff)) break;
				backoff += order.backoff[c] - BACKOFF_OFFSET;
			}
			return backoff;
		}

		/** -16 * ln(probability) of a word in this context */
		getCost(context, id) {
			if (!id) return UNKNOWN_WORD_COST;
			let cost = null;
			const backoff = this.walk(context, (order, c, b) => {
				for (let i = order.start[c]; i < order.start[c + 1]; i++) {
					if (order.next[i] === id) { cost = b + order.costs[i]; return true; }
				}
				return false;
			});
			return cost !== null ? cost : Math.min(backoff + this.unigramCosts[id - FIRST_WORD], UNKNOWN_WORD_COST - 1);
		}

		/** The next words: [{id, word, cost}] */
		getNext(context, limit, firstLetters) {
			const seen = new Set(), found = [];
			const allowed = id => this.isSuggestible(id) && (!firstLetters || firstLetters.includes(this.getWord(id)[0].toLowerCase()));
			const backoff = this.walk(context, (order, c, b) => {
				for (let i = order.start[c], count = 0; i < order.start[c + 1] && count < limit; i++) {
					const id = order.next[i];
					if (seen.has(id)) continue;
					seen.add(id);
					if (allowed(id)) { found.push({id, word: this.getWord(id), cost: b + order.costs[i]}); count++; }
				}
				return false;
			});
			for (let id = FIRST_WORD, count = 0; id < this.words.length + FIRST_WORD && count < limit; id++) {
				if (!seen.has(id) && allowed(id)) {
					found.push({id, word: this.getWord(id), cost: Math.min(backoff + this.unigramCosts[id - FIRST_WORD], UNKNOWN_WORD_COST - 1)});
					count++;
				}
			}
			return sort(found).slice(0, limit);
		}

		getCompletions(context, sequence, limit) {
			if (!sequence || sequence.length >= MAX_DIGITS) return [];
			const ids = new Set();
			const matches = id => {
				const d = this.digits[id - FIRST_WORD];
				return d && d.length > sequence.length && d.startsWith(sequence) && this.isSuggestible(id);
			};
			this.walk(context, (order, c) => {
				for (let i = order.start[c], count = 0; i < order.start[c + 1] && count < limit; i++) {
					if (!ids.has(order.next[i]) && matches(order.next[i])) { ids.add(order.next[i]); count++; }
				}
				return false;
			});
			for (let id = FIRST_WORD, count = 0; id < this.words.length + FIRST_WORD && count < limit; id++) {
				if (matches(id)) { ids.add(id); count++; }
			}
			return sort([...ids].map(id => ({id, word: this.getWord(id), cost: this.getCost(context, id)}))).slice(0, limit);
		}

		getWordsWithPrefix(context, prefix, limit) {
			const ids = new Set(), matches = id => this.isSuggestible(id) && getPrefixEnd(this.getWord(id), prefix) >= 0;
			this.walk(context, (order, c) => {
				for (let i = order.start[c], count = 0; i < order.start[c + 1] && count < limit; i++) {
					if (!ids.has(order.next[i]) && matches(order.next[i])) { ids.add(order.next[i]); count++; }
				}
				return false;
			});
			for (let id = FIRST_WORD, count = 0; id < this.words.length + FIRST_WORD && count < limit; id++) {
				if (matches(id)) { ids.add(id); count++; }
			}
			return sort([...ids].map(id => ({id, word: this.getWord(id), cost: this.getCost(context, id)}))).slice(0, limit);
		}

		/** words for exactly these keys, including proper names, but not the blocked ones */
		getExact(context, sequence, limit) {
			const ids = (this.bySequence.get(sequence) || []).filter(id => this.isSuggestible(id) || this.flags[id - FIRST_WORD] & 2);
			return sort(ids.map(id => ({id, word: this.getWord(id), cost: this.getCost(context, id)}))).slice(0, limit);
		}

		/** words with exactly one neighbouring key pressed by mistake */
		getFuzzy(context, sequence, limit) {
			const found = [];
			if (sequence.length > MAX_DIGITS) return found;
			for (let i = 0; i < sequence.length; i++) {
				for (let key = 2; key <= 9; key++) {
					const slip = getSlipCost(Number(sequence[i]), key);
					if (!slip) continue;
					for (const id of this.bySequence.get(sequence.slice(0, i) + key + sequence.slice(i + 1)) || []) {
						if (this.isSuggestible(id)) found.push({id, word: this.getWord(id), cost: this.getCost(context, id) + slip});
					}
				}
			}
			return sort(found).slice(0, limit);
		}

		next(prevWords, k, firstLetters) { return new Mix(this).next(prevWords, k, firstLetters); }
		candidates(digits, prevWords, k, fuzzy) { return new Mix(this).candidates(digits, prevWords, k, fuzzy); }
		withPrefix(prefix, prevWords, k) { return new Mix(this).withPrefix(prefix, prevWords, k); }
	}


	/** LanguageMix: predicts in one or two languages at the same time. The first one is the selected by the user. */
	class Mix {
		constructor(primary, secondary = null) { this.models = secondary ? [primary, secondary] : [primary]; }

		getParts(text) {
			if (this.models.length < 2) return [{model: this.models[0], context: this.models[0].getContext(text), penalty: 0}];
			const costs = [[], []], contexts = this.models.map((m, i) => m.getContext(text, costs[i]));
			let p = PRIMARY_LANGUAGE;
			costs[0].forEach((cost, i) => {
				if (cost < 0 || costs[1][i] < 0) return; // names are the same in all languages
				p = p / (p + (1 - p) * Math.exp((cost - costs[1][i]) / 16));
				p = p * (1 - SWITCH) + (1 - p) * SWITCH;
			});
			return this.models.map((model, i) => ({model, context: contexts[i], penalty: Math.round(-16 * Math.log(i ? 1 - p : p))}));
		}

		search(parts, limit, run, penaltyFactor = 1) {
			const best = new Map();
			for (const {model, context, penalty} of parts) {
				for (const c of run(model, context)) {
					const key = c.word.toLowerCase(), cost = c.cost + penaltyFactor * penalty;
					if (!best.has(key) || cost < best.get(key).cost) best.set(key, {id: c.id, word: c.word, cost});
				}
			}
			return sort([...best.values()]).slice(0, limit);
		}

		getCost(parts, word, otherCaseCost) {
			return Math.min(...parts.map(({model, context, penalty}) => {
				const id = model.getId(word);
				return id ? model.getCost(context, id) + penalty + (model.getWord(id) === word ? 0 : otherCaseCost) : Infinity;
			}));
		}

		next(prevWords, k = 8, firstLetters = null) {
			return this.search(this.getParts(prevWords), k, (m, c) => m.getNext(c, k, firstLetters), NEXT_WORD_PENALTY).map(c => c.word);
		}

		/** WordRanker.rankByPrefix(): the words that begin with these letters, for the QWERTY keyboard */
		withPrefix(prefix, prevWords = '', k = 8) {
			const parts = this.getParts(prevWords), found = this.search(parts, 12, (m, c) => m.getWordsWithPrefix(c, prefix, 12));
			const seen = new Set(found.map(c => c.word.toLowerCase()));
			for (const words of prefix.length > 2 ? this.models[0].extra.values() : []) {
				for (const word of words) if (getPrefixEnd(word, prefix) >= 0 && !seen.has(word.toLowerCase())) found.push({word, cost: UNKNOWN_WORD_COST + parts[0].penalty + word.length});
			}
			return sort(found.map((c, id) => ({id, word: c.word, cost: c.cost + (getPrefixEnd(c.word, prefix) === c.word.length ? 0 : COMPLETION_COST)}))).slice(0, k).map(c => c.word);
		}

		/** WordRanker.rank(). The first one is what appears in the text field while typing. */
		candidates(digits, prevWords = '', k = 8, fuzzy = true) {
			digits = String(digits);
			if (!/^[2-9]+$/.test(digits)) return [];
			let text = Array.isArray(prevWords) ? prevWords.map(w => w + ' ').join('') : prevWords || '';
			while (text && (isLetter(text[text.length - 1]) || isJoiner(text[text.length - 1]))) text = text.slice(0, -1);
			const parts = this.getParts(text), primary = this.models[0];

			if (digits.length === 1) {
				return sort([...primary.keys[digits]].map((letter, id) => {
					const best = parts.filter(p => p.model.getId(letter)).sort((a, b) => a.penalty - b.penalty)[0];
					const word = !best || best === parts[0] ? letter : best.model.getWord(best.model.getId(letter));
					return {word, id, cost: Math.min(this.getCost(parts, letter, 0), LETTER_COST)};
				})).map(c => c.word).slice(0, k);
			}

			let exact = (primary.bySequence.get(digits) || []).map((id, order) => ({id: order, word: primary.getWord(id), cost: this.getCost(parts, primary.getWord(id), OTHER_CASE_COST)}));
			for (const word of primary.extra.get(digits) || []) exact.push({id: exact.length, word, cost: Math.min(this.getCost(parts, word, OTHER_CASE_COST), UNKNOWN_WORD_COST + parts[0].penalty)});
			if (parts[1]) parts[1].model.getExact(parts[1].context, digits, MAX_OTHER_LANGUAGE).forEach(c => exact.push({id: exact.length, word: c.word, cost: c.cost + parts[1].penalty}));
			const seen = new Set(), others = [];
			const isNew = c => !seen.has(c.word.toLowerCase()) && seen.add(c.word.toLowerCase());
			exact = sort(exact).filter(isNew);
			for (const c of this.search(parts, MAX_COMPLETIONS, (m, c) => m.getCompletions(c, digits, MAX_COMPLETIONS))) {
				if (isNew(c)) others.push({id: 1000 + others.length, word: c.word, cost: c.cost + COMPLETION_COST});
			}
			let firstFuzzy = null;
			const likely = parts[1] && parts[1].penalty < parts[0].penalty ? parts[1] : parts[0]; // do not "correct" words to the other language
			if (fuzzy && digits.length >= MIN_FUZZY_LENGTH) {
				for (const c of likely.model.getFuzzy(likely.context, digits, MAX_FUZZY)) {
					if (!isNew(c)) continue;
					const item = {id: 1000 + others.length, word: c.word, cost: c.cost};
					firstFuzzy = firstFuzzy || item;
					others.push(item);
				}
			}

			const best = exact.length ? (firstFuzzy && firstFuzzy.cost < exact[0].cost ? firstFuzzy : exact[0]) : null;
			const rest = sort(others.concat(exact).filter(c => c !== best));
			return (best ? [best] : []).concat(rest).map(c => c.word).slice(0, k);
		}
	}


	const baseLetter = c => c.normalize('NFD')[0];


	/** PrefixMatcher.getEnd(): the position after the prefix, or -1. "cancion" matches "canción", "dont" matches "don't" */
	function getPrefixEnd(word, prefix) {
		let w = 0;
		for (let p = 0; p < prefix.length; p++, w++) {
			const typed = prefix[p].toLowerCase();
			if (w > 0 && word[w] === "'" && typed !== "'") w++;
			if (w >= word.length) return -1;
			const letter = word[w].toLowerCase();
			if (typed !== letter && typed !== baseLetter(letter)) return -1;
		}
		return w;
	}


	function sort(items) {
		return items.sort((a, b) => a.cost - b.cost || a.id - b.id);
	}


	function getSlipCost(typed, intended) {
		if (typed < 2 || typed > 9 || typed === intended) return 0;
		const rows = Math.abs(Math.floor((typed - 1) / 3) - Math.floor((intended - 1) / 3)), columns = Math.abs((typed - 1) % 3 - (intended - 1) % 3);
		return rows > 1 || columns > 1 ? 0 : rows + columns === 1 ? SIDE_SLIP_COST : DIAGONAL_SLIP_COST;
	}


	let current = null;
	const api = {
		loadModel: json => (current = new Model(json)),
		mix: (primary, secondary) => new Mix(primary, secondary),
		use: model => { current = model; },
		next: (prevWords, k, firstLetters) => current.next(prevWords, k, firstLetters),
		candidates: (digits, prevWords, k, fuzzy) => current.candidates(digits, prevWords, k, fuzzy),
	};
	root.TT9LM = api;
	if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof window !== 'undefined' ? window : globalThis);
