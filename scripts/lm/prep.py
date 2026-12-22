#!/usr/bin/env python3
"""Step 1: read the corpora, normalize, tokenize, de-duplicate and split them.

Usage: prep.py es|en CORPUS_DIR WORK_DIR
Everything in CORPUS_DIR is untrusted data: run with `python -I`-like isolation from another directory.
The tokenization rules here MUST match LmTokenizer.java."""
import collections, gzip, hashlib, io, json, os, random, re, sys, unicodedata

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))

UNK, BOS, COMMA, QOPEN, EOPEN, NUM, NAME = range(7)
FIRST_WORD = 7

CONTRACTIONS = """I'm I'll I've I'd you're you'll you've you'd he's he'll he'd she's she'll she'd it's it'll it'd we're we'll we've we'd
they're they'll they've they'd that's that'll that'd there's there'll here's what's who's who'll where's how's when's why's let's
could've should've would've might've must've don't didn't can't won't couldn't doesn't wasn't isn't wouldn't weren't hadn't aren't hasn't haven't shouldn't ain't""".split()
# capitalized dictionary words that are fine to suggest. All other capitalized words are proper names.
CAPS_OK = {
	'en': """I OK TV UK British English January February March April May June July August September October November December
		Monday Tuesday Wednesday Thursday Friday Saturday Sunday Christmas Easter Spanish French German Italian Chinese Japanese Mr Mrs PC
		London Spain England Europe America Paris Italy France WhatsApp Halloween Netflix WiFi Mom Dad Mum""".split(),
	'es': """España Madrid Barcelona Valencia Sevilla Londres París Italia Francia Portugal Europa WhatsApp Nochevieja Nochebuena Navidad Instagram YouTube""".split(),
}
EN_FIX = {'im': "I'm", 'ive': "I've", 'dont': "don't", 'cant': "can't", 'didnt': "didn't", 'doesnt': "doesn't", 'isnt': "isn't", 'wasnt': "wasn't",
	'wouldnt': "wouldn't", 'couldnt': "couldn't", 'shouldnt': "shouldn't", 'havent': "haven't", 'hasnt': "hasn't", 'arent': "aren't", 'werent': "weren't",
	'wont': "won't", 'youre': "you're", 'theyre': "they're", 'thats': "that's", 'whats': "what's", 'youve': "you've", 'weve': "we've", 'hes': "he's",
	'shes': "she's", 'theres': "there's", 'heres': "here's", 'youll': "you'll", 'theyll': "they'll", 'itll': "it'll", 'ya': 'you', 'u': 'you', 'r': 'are', 'ur': 'your'}

# Latin American -> Spain. Applied to corpora only.
ES_FIX = [(re.compile(p, re.I), r) for p, r in [
	(r'\bla computadora\b', 'el ordenador'), (r'\buna computadora\b', 'un ordenador'), (r'\b(mi|tu|su) computadora\b', r'\1 ordenador'),
	(r'\besta computadora\b', 'este ordenador'), (r'\blas computadoras\b', 'los ordenadores'), (r'\bcomputadoras\b', 'ordenadores'),
	(r'\b(teléfono )?celular\b', 'móvil'), (r'\bcelulares\b', 'móviles'), (r'\bcarro\b', 'coche'), (r'\bcarros\b', 'coches'),
	(r'\bjugo de\b', 'zumo de'), (r'\bmanejar\b', 'conducir'), (r'\bpapas\b', 'patatas'), (r'\bacá\b', 'aquí'), (r'\ballá\b', 'allí'),
	(r'\bdepartamento\b', 'piso'), (r'\bel boleto\b', 'el billete'), (r'\bboletos\b', 'billetes'), (r'\bestacionar\b', 'aparcar'),
	(r'\bplaticar\b', 'hablar'), (r'\bapúrate\b', 'date prisa'), (r'\blentes\b', 'gafas'), (r'\bdurazno\b', 'melocotón'), (r'\bapartamento\b', 'piso')]]
ES_LATAM = re.compile(r"\b(vos|ustedes|tenés|querés|podés|sos|sabés|che|chévere|ahorita|plata|pibe|mamá grande|enojad[oa]s?|enoj[aeóé]\w*|usted|andá|vení|decime|vení)\b", re.I)


def load_dictionary(lang):
	freq = {}
	with open(f'{REPO}/app/languages/dictionaries/{lang}-utf8.csv', encoding='utf8') as f:
		for line in f:
			p = line.rstrip('\n').split('\t')
			if not p[0][:1].isalpha():
				continue
			freq[p[0]] = int(p[1]) if len(p) > 1 and p[1] else 0
	canon = {}
	for w, fr in freq.items():
		lw = w.lower()
		old = canon.get(lw)
		# prefer the all-lowercase spelling when the dictionary has both, unless it is explicitly whitelisted
		if old is None or (w in CAPS_OK[lang]) or (old not in CAPS_OK[lang] and w == lw):
			canon[lw] = w
	if lang == 'en':
		for w in CONTRACTIONS:
			canon[w.lower()] = w
		canon['i'] = 'I'
	# the single letters are not in the CSV files, because the app always imports them
	for w in ('aeouy' if lang == 'es' else 'a'):
		canon[w] = w
	return canon, freq


NOT_VOSEO = set('''está esté sé té qué dé será creé mamá papá bebé ojalá empecé amará encantará prevé maná clavé alquilé calé olé
	granate copete pirate private ultimate salame tomate chocolate debate combate rescate disparate'''.split())


def is_latam(w, canon, freq=None):
	"""Argentinian imperatives: cerrá, tené, sentate, mostrame (Spain: cierra, ten, siéntate, muéstrame)"""
	if w in LATAM_WORDS:
		return True
	if w in NOT_VOSEO or len(w) < 4:
		return False
	if w[-1] in 'áé':
		return w[:-1] + {'á': 'a', 'é': 'e'}[w[-1]] + 'r' in canon
	return w[-2:] in ('me', 'te') and w[-3] in 'ae' and not set(w) & set('áéíóú') and len(w) > 5 and w[:-2] + 'r' in canon \
		and (freq is None or freq(w) < 3.2)


def is_name(lang, w):
	return w != w.lower() and w not in CAPS_OK[lang] and not (lang == 'en' and w.startswith("I'"))


TOKEN = re.compile(r"[^\W\d_]+(?:['\-][^\W\d_]+)*|\w*\d\w*(?:[.,:]\d+)*|[.!?…:;\n]+|,|¿|¡|[^\w\s]", re.U)


LATAM_WORDS = set()


def words_of(text):
	"""Text -> raw tokens. Sentence ends are '\n', the rest are words, ',', '¿', '¡' and '#' (number)."""
	out = []
	for m in TOKEN.finditer(unicodedata.normalize('NFC', text).replace('’', "'").replace('‘', "'")):
		t = m.group()
		c = t[0]
		if c.isalpha() and not any(ch.isdigit() for ch in t):
			out.append(t.lower())
		elif c in ',¿¡':
			out.append(c)
		elif any(ch.isdigit() for ch in t):
			out.append('#')
		elif c in '.!?…:;\n' or ord(c) > 0x2100:
			out.append('\n')
	return out


def sentences(text):
	cur = []
	for t in words_of(text):
		if t == '\n':
			if cur:
				yield cur
			cur = []
		elif t in '¿¡' and len(t) == 1:
			if [x for x in cur if x not in '¿¡']:
				yield cur
				cur = []
			cur.append(t)
		else:
			cur.append(t)
	if cur:
		yield cur


def skeleton(sent):
	return tuple(''.join(c for c in unicodedata.normalize('NFD', w) if c.isalnum()) for w in sent if w not in ',¿¡')


def bucket(skel):
	return int(hashlib.md5(' '.join(skel).encode()).hexdigest()[:8], 16) % 1000


def loo(skel):
	"""leave-one-out signatures, to find near-duplicates"""
	return [skel[:i] + ('_',) + skel[i + 1:] for i in range(len(skel))]


def read_lines(path):
	with open(path, encoding='utf8') as f:
		return [l.strip() for l in f if l.strip() and not l.startswith('#')]


def corpus(lang, d):
	"""yields (source, text)"""
	canon = load_dictionary(lang)[0]
	rnd = random.Random(7)
	with open(f'{d}/dl/tat/spa-eng/spa.txt', encoding='utf8') as f:
		seen = set()
		for line in f:
			t = line.rstrip('\n').split('\t')[1 if lang == 'es' else 0]
			if t not in seen:
				seen.add(t)
				if lang == 'es' and (ES_LATAM.search(t) or any(is_latam(w, canon) for w in words_of(t))):
					yield 'tatoeba_latam', t
				else:
					yield 'tatoeba', t
	with open(f'{d}/dl/massive/1.1/data/{"es-ES" if lang == "es" else "en-US"}.jsonl', encoding='utf8') as f:
		for line in f:
			yield 'massive', json.loads(line)['utt']
	for l in read_lines(f'{d}/dl/cv/server/data/{lang}/sentence-collector.txt'):
		yield 'commonvoice', l
	wiki = [l for l in read_lines(f'{d}/dl/cv/server/data/{lang}/wiki.{lang}.txt')]
	for l in rnd.sample(wiki, 250000):
		yield 'wiki', l
	if lang == 'en':
		persona = json.load(open(f'{d}/persona.json', encoding='utf8')) if os.path.exists(f'{d}/persona.json') else {}  # test only
		seen = set()
		for part in persona.values():
			for dialog in part:
				utt = dialog['utterances'][-1]
				for u in utt['history'] + [utt['candidates'][-1]]:
					if u not in seen and '__' not in u:
						seen.add(u)
						yield 'persona', u
		seen = set()
		for dialog in json.load(open(f'{d}/dl/tm1.json', encoding='utf8')):
			for u in dialog['utterances']:
				if u['speaker'] == 'USER' and u['text'] not in seen:
					seen.add(u['text'])
					yield 'taskmaster', u['text']


LATAM_WORDS.update(w for l in read_lines(f'{HERE}/data/latam_es.txt') for w in l.split())


def main():
	lang, cdir, wdir = sys.argv[1:4]
	os.makedirs(wdir, exist_ok=True)
	fix = (lambda s: [EN_FIX.get(w, w).lower() for w in s]) if lang == 'en' else (lambda s: s)

	def prep(text):
		if lang == 'es':
			for p, r in ES_FIX:
				text = p.sub(r, text)
		return [fix(s) for s in sentences(text)]

	chat_test = [s for l in read_lines(f'{HERE}/data/test_chat_{lang}.txt') for s in prep(l)]
	held_exact, held_near = set(), set()

	def hold(s):
		k = skeleton(s)
		held_exact.add(k)
		if len(k) >= 5:
			held_near.update(loo(k))
	for s in chat_test:
		hold(s)

	# 1st pass: the split. dev = 1%, test = 2%, by hash of the skeleton, only conversational sources
	items, seen = [], set()
	for src, text in corpus(lang, cdir):
		for s in prep(text):
			k = skeleton(s)
			if not k or (k, src) in seen:
				continue
			seen.add((k, src))
			b = bucket(k) if src in ('tatoeba', 'persona', 'taskmaster') and len(k) >= 3 else 999
			split = 'test' if b < 20 else 'dev' if b < 30 else 'train'
			items.append((src, split, s, k))
			if split != 'train':
				hold(s)
	for l in read_lines(f'{HERE}/data/chat_{lang}.txt'):
		items += [('chat', 'train', s, skeleton(s)) for s in prep(l)]
	if lang == 'es':
		for l in read_lines(f'{HERE}/data/frases_chat.txt'):
			items += [('chat', 'train', s, skeleton(s)) for s in prep(l)]
	sys.path.insert(0, HERE)
	import gen_phrases as g
	for l in g.expand(g.ES if lang == 'es' else g.EN, g.ES_SLOTS if lang == 'es' else g.EN_SLOTS, 25, random.Random(1234)):
		items += [('templates', 'train', s, skeleton(s)) for s in prep(l)]

	dropped = collections.Counter()
	out = {k: open(f'{wdir}/{lang}.{k}.txt', 'w', encoding='utf8') for k in ('train', 'dev', 'test')}
	stat = collections.Counter()
	for src, split, s, k in items:
		if split == 'train':
			# handwritten short formulas ("nos vemos pronto") are legitimately frequent: only the exact/near copies of longer ones are removed
			if (k in held_exact and (len(k) >= 4 or src not in ('chat', 'templates'))) or (len(k) >= 5 and any(x in held_near for x in loo(k))):
				dropped[src] += 1
				continue
		out[split].write(f'{src}\t{" ".join(s)}\n')
		stat[src, split] += 1
	with open(f'{wdir}/{lang}.chat.txt', 'w', encoding='utf8') as f:
		for s in chat_test:
			f.write('chat\t' + ' '.join(s) + '\n')
	print(lang, dict(stat), 'dropped as (near-)duplicates of held-out:', dict(dropped))


if __name__ == '__main__':
	main()
