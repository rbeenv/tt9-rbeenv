/*
 * TT9 Plus language model for the web preview. No dependencies. The logic and the integer arithmetic are the same as in
 * NextWordModel, LmTokenizer, KeyNeighbours and WordRanker (Java). Works in browsers (window.TT9LM) and in node (require).
 *
 * const es = TT9LM.loadModel(await (await fetch('es.json')).json());
 * es.next('estoy hasta los ', 8)                    -> ['huevos', ...]
 * es.candidates('2272', 'voy a la ', 8, true)       -> ['casa', ...]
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
	const UNKNOWN_WORD_COST = 288, COMPLETION_COST = 24, LETTER_COST = 140, SIDE_SLIP_COST = 80, DIAGONAL_SLIP_COST = 104;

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
			this.bySequence = new Map();
			this.digits.forEach((d, i) => { if (d) { if (!this.bySequence.has(d)) this.bySequence.set(d, []); this.bySequence.get(d).push(i + FIRST_WORD); } });
		}

		getId(word) { return this.ids.get(word.toLowerCase()) || 0; }
		getWord(id) { return this.words[id - FIRST_WORD]; }
		isSuggestible(id) { return !(this.flags[id - FIRST_WORD] & 1); }

		/** LmTokenizer.getContext(). The text must be complete, i.e. it must not begin in the middle of a sentence. */
		getContext(prevWords) {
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
				return d !== null && d.length > sequence.length && d.startsWith(sequence) && this.isSuggestible(id);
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

		next(prevWords, k = 8, firstLetters = null) {
			return this.getNext(this.getContext(prevWords), k, firstLetters).map(c => c.word);
		}

		/** WordRanker.rank(). The first one is what appears in the text field while typing. */
		candidates(digits, prevWords = '', k = 8, fuzzy = true) {
			digits = String(digits);
			if (!/^[2-9]+$/.test(digits)) return [];
			let text = Array.isArray(prevWords) ? prevWords.map(w => w + ' ').join('') : prevWords || '';
			while (text && (isLetter(text[text.length - 1]) || isJoiner(text[text.length - 1]))) text = text.slice(0, -1);
			const context = this.getContext(text);

			if (digits.length === 1) {
				const letters = [...this.keys[digits]].map((word, order) => {
					const id = this.getId(word);
					return {word, id: order, cost: id ? Math.min(this.getCost(context, id), LETTER_COST) : LETTER_COST};
				});
				return sort(letters).map(c => c.word).slice(0, k);
			}

			const exact = sort((this.bySequence.get(digits) || []).map((id, order) => ({id: order, word: this.getWord(id), cost: this.getCost(context, id)})));
			const seen = new Set(exact.map(c => c.word.toLowerCase())), others = [];
			const isNew = c => !seen.has(c.word.toLowerCase()) && seen.add(c.word.toLowerCase());
			for (const c of this.getCompletions(context, digits, MAX_COMPLETIONS)) {
				if (isNew(c)) others.push({id: 1000 + others.length, word: c.word, cost: c.cost + COMPLETION_COST});
			}
			let firstFuzzy = null;
			if (fuzzy && digits.length >= MIN_FUZZY_LENGTH) {
				for (const c of this.getFuzzy(context, digits, MAX_FUZZY)) {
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
		use: model => { current = model; },
		next: (prevWords, k, firstLetters) => current.next(prevWords, k, firstLetters),
		candidates: (digits, prevWords, k, fuzzy) => current.candidates(digits, prevWords, k, fuzzy),
	};
	root.TT9LM = api;
	if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof window !== 'undefined' ? window : globalThis);
