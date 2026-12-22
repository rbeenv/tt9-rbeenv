#!/usr/bin/env python3
"""Step 2: weighted n-gram counts -> interpolated Kneser-Ney style model -> pruning -> compact binary.

Usage: train.py es|en WORK_DIR OUT.bin [--entries2 N --entries3 N --entries4 N --vocab N] [--dev]
Costs are -ln(P) in 1/16 nat, so all the run-time arithmetic is integer and identical in Java and JavaScript."""
import argparse, collections, os, struct, sys
import numpy as np
from prep import load_dictionary, is_name, is_latam, read_lines, HERE, UNK, BOS, COMMA, QOPEN, EOPEN, NUM, NAME, FIRST_WORD

# persona: only for testing, its licence is not clear
WEIGHTS = {
	'es': dict(chat=6.0, templates=0.6, tatoeba=1.0, tatoeba_latam=0.3, massive=0.25, commonvoice=0.3, wiki=0.02),
	'en': dict(chat=8.0, templates=1.0, tatoeba=1.0, massive=0.15, commonvoice=0.1, wiki=0.01, persona=0, taskmaster=0.4),
}
SCALE = 16
SPECIAL = {',': COMMA, '¿': QOPEN, '¡': EOPEN, '#': NUM}
FLAG_NO_SUGGEST = 1  # bit 1 = proper name


def load_blocked(lang):
	return set(w.lower() for l in read_lines(f'{HERE}/data/blocked_{lang}.txt') for w in l.split())


def build_vocab(lang, train, size):
	import wordfreq
	canon, dict_freq = load_dictionary(lang)
	blocked = load_blocked(lang)
	W = WEIGHTS[lang]
	counts = collections.Counter()
	for src, toks in train:
		w = W[src]
		for t in toks:
			if t in canon:
				counts[t] += w
	total = sum(counts.values())
	p = {}
	for lw, w in canon.items():
		if '-' in lw or (len(lw) == 1 and lw not in ('aeouy' if lang == 'es' else 'ai')):
			continue
		z = wordfreq.word_frequency(lw, lang)
		c = counts.get(lw, 0) / total
		if z > 0 or c > 0:
			p[lw] = 0.5 * c + 0.5 * z
	top = sorted(p, key=lambda w: (-p[w], w))[:size]
	s = sum(p[w] for w in top)
	words = [canon[w] for w in top]
	uni = np.array([p[w] / s for w in top])
	if lang == 'es':
		blocked |= set(w for w in top if is_latam(w, canon, lambda x: wordfreq.zipf_frequency(x, 'es')))
	flags = np.array([3 if is_name(lang, w) else FLAG_NO_SUGGEST if lw in blocked else 0 for lw, w in zip(top, words)], np.uint8)
	ids = {lw: (NAME if is_name(lang, w) else i + FIRST_WORD) for i, (lw, w) in enumerate(zip(top, words))}
	return words, uni, flags, ids


def encode(sent, ids):
	out = [BOS]
	for t in sent:
		out.append(SPECIAL.get(t) if t in SPECIAL else ids.get(t, UNK))
	return out


def ngram_table(streams, n):
	"""streams: list of (id array with sentence starts at BOS, weight). Returns sorted unique keys (oldest word in the
	high bits, predicted word in the low 16) and their weighted counts."""
	keys, w = [], []
	for a, weight in streams:
		N = len(a) - n + 1
		win = np.stack([a[i:i + N] for i in range(n)]).astype(np.uint64)
		nxt = win[-1]
		ok = nxt >= NAME  # only words (and names, as probability mass) are predicted
		for i in range(1, n):
			ok &= win[i] != BOS
		for i in range(0, n - 1):
			ok &= win[i] != UNK
		k = np.zeros(N, np.uint64)
		for i in range(n):
			k = (k << np.uint64(16)) | win[i]
		k = k[ok]
		keys.append(k)
		w.append(np.broadcast_to(weight, N)[ok] if np.isscalar(weight) else weight[n - 1:][ok])
	k = np.concatenate(keys)
	w = np.concatenate(w)
	order = np.argsort(k, kind='stable')
	k, w = k[order], w[order]
	start = np.flatnonzero(np.r_[True, k[1:] != k[:-1]])
	return k[start], np.add.reduceat(w, start)


def lookup(keys, vals, q, default=0.0):
	i = np.searchsorted(keys, q)
	i[i == len(keys)] = 0
	return np.where(keys[i] == q, vals[i], default), keys[i] == q


class Model:
	pass


def train(lang, words, uni, flags, ids, data, limits, D=(0.75, 0.8, 0.85), kn=True):
	W = WEIGHTS[lang]
	arr, wt = [], []
	for src, toks in data:
		e = encode(toks, ids)
		arr += e
		wt += [W[src]] * len(e)
	a, wt = np.array(arr, np.uint64), np.array(wt, np.float64)
	V = len(words) + FIRST_WORD
	p1 = np.zeros(V)
	p1[FIRST_WORD:] = uni * 0.97
	p1[NAME] = 0.03
	tabs = {n: ngram_table([(a, wt)], n) for n in (2, 3, 4)}
	mask = lambda bits: np.uint64((1 << bits) - 1)
	soft = lambda c: np.minimum(c, 1.0)

	def left_types(n):
		"""Kneser-Ney continuation counts for order n: how many different words precede the n-gram"""
		k, c = tabs[n + 1]
		low = k & mask(16 * n)
		o = np.argsort(low, kind='stable')
		low, s = low[o], soft(c)[o]
		st = np.flatnonzero(np.r_[True, low[1:] != low[:-1]])
		return low[st], np.add.reduceat(s, st)

	full = {}  # order -> (keys, interpolated probability, count), before pruning
	lam = {}
	for n in (2, 3, 4):
		k, raw = tabs[n]
		c = raw
		if kn and n < 4:
			lk, lc = left_types(n)
			cont, _ = lookup(lk, lc, k)
			first = (k >> np.uint64(16 * (n - 1))) == BOS  # nothing precedes the sentence start: real counts
			c = np.where(first, raw, np.maximum(cont, soft(raw) * 0.5))
		ctx = k >> np.uint64(16)
		st = np.flatnonzero(np.r_[True, ctx[1:] != ctx[:-1]])
		tot = np.add.reduceat(c, st)
		typ = np.add.reduceat(soft(c), st)
		size = np.diff(np.r_[st, len(k)])
		d = D[n - 2]
		lm = (d * typ + 0.4) / (tot + 0.4)
		low = k & mask(16 * (n - 1))
		if n == 2:
			plow = p1[low.astype(np.int64)]
		else:
			plow = p_interp(full, lam, p1, n - 1, low)
		pr = np.repeat(1 / (tot + 0.4), size) * (c - d * soft(c)) + np.repeat(lm, size) * plow
		full[n] = (k, pr, raw)
		lam[n] = (ctx[st], lm)

	# pruning: keep what changes the probability the most, weighted by how often it is needed
	kept = {}
	m = Model()
	m.p1 = p1
	arpa = {}
	for n in (2, 3, 4):
		k, pr, raw = full[n]
		low = k & mask(16 * (n - 1))
		pbo = p1[low.astype(np.int64)] if n == 2 else arpa_prob(arpa, p1, n - 1, low)
		ctx = k >> np.uint64(16)
		if n > 2:
			bow_n = np.ones(len(k))
		gain = raw * (np.log(pr) - np.log(np.maximum(pbo, 1e-12)))
		ok = (gain > 0) & ((k & mask(16)) != NAME)
		idx = np.flatnonzero(ok)
		if len(idx) > limits[n]:
			idx = idx[np.argpartition(-gain[idx], limits[n])[:limits[n]]]
		idx.sort()
		k, pr = k[idx], np.minimum(pr[idx], 0.98)
		pbo = pbo[idx]
		ctx = k >> np.uint64(16)
		st = np.flatnonzero(np.r_[True, ctx[1:] != ctx[:-1]])
		num = 1 - np.add.reduceat(pr, st)
		den = 1 - np.add.reduceat(pbo, st)
		bow = np.clip(num, 0.01, 1) / np.clip(den, 0.05, 1)
		arpa[n] = (k, pr, ctx[st], bow)
	m.arpa, m.words, m.uni, m.flags, m.ids = arpa, words, uni, flags, ids
	return m


def p_interp(full, lam, p1, n, key):
	if n == 1:
		return p1[key.astype(np.int64)]
	low = key & np.uint64((1 << (16 * (n - 1))) - 1)
	pl = p_interp(full, lam, p1, n - 1, low)
	v, hit = lookup(full[n][0], full[n][1], key)
	l, _ = lookup(lam[n][0], lam[n][1], key >> np.uint64(16), 1.0)
	return np.where(hit, v, l * pl)


def arpa_prob(arpa, p1, n, key):
	if n == 1:
		return p1[key.astype(np.int64)]
	low = key & np.uint64((1 << (16 * (n - 1))) - 1)
	pl = arpa_prob(arpa, p1, n - 1, low)
	k, pr, cx, bow = arpa[n]
	v, hit = lookup(k, pr, key)
	b, _ = lookup(cx, bow, key >> np.uint64(16), 1.0)
	return np.where(hit, v, b * pl)


def quant(p):
	return np.clip(np.rint(-np.log(np.maximum(p, 1e-30)) * SCALE), 0, 255).astype(np.uint8)


def varint(values):
	out = bytearray()
	for v in values:
		v = int(v)
		while v > 127:
			out.append((v & 127) | 128)
			v >>= 7
		out.append(v)
	return bytes(out)


def write(m, path):
	"""See LmFile format in README.md"""
	blob = '\n'.join(m.words).encode('utf8')
	with open(path, 'wb') as f:
		f.write(b'TLM1')
		f.write(struct.pack('>ii', len(m.words), len(blob)))
		f.write(blob)
		f.write(m.flags.tobytes())
		f.write(quant(m.uni * 0.97).tobytes())
		for n in (2, 3, 4):
			k, pr, cx, bow = m.arpa[n]
			q = quant(pr)
			ctx = k >> np.uint64(16)
			nxt = (k & np.uint64(0xffff)).astype(np.uint16)
			# context key: most recent word in the high bits
			rk = np.zeros(len(ctx), np.uint64)
			for i in range(n - 1):
				rk = (rk << np.uint64(16)) | ((ctx >> np.uint64(16 * i)) & np.uint64(0xffff))
			o = np.lexsort((nxt, q, rk))
			rk, q, nxt = rk[o], q[o], nxt[o]
			st = np.flatnonzero(np.r_[True, rk[1:] != rk[:-1]])
			size = np.diff(np.r_[st, len(rk)])
			keys = rk[st]
			# bow is stored in ctx order, look it up through the original key
			b, hit = lookup(cx, bow, ctx[o][st])
			assert hit.all()
			bq = np.clip(np.rint((-np.log(b) + 2) * SCALE), 0, 255).astype(np.uint8)
			deltas = np.r_[keys[:1], keys[1:] - keys[:-1]]
			kb, sb = varint(deltas), varint(size)
			f.write(struct.pack('>iiii', len(keys), len(rk), len(kb), len(sb)))
			f.write(kb); f.write(sb); f.write(bq.tobytes())
			f.write(nxt.astype('>u2').tobytes()); f.write(q.tobytes())
			print(f'  order {n}: {len(keys)} contexts, {len(rk)} n-grams')
	print(f'  {path}: {os.path.getsize(path)} bytes, vocabulary {len(m.words)}')


def load(wdir, lang, split):
	with open(f'{wdir}/{lang}.{split}.txt', encoding='utf8') as f:
		return [(s, t.split()) for s, t in (l.rstrip('\n').split('\t') for l in f)]


def without_marks(data):
	"""People often skip ¿ and ¡ in chats, so the model also learns every sentence without them."""
	out = []
	for s, t in data:
		out.append((s, t))
		if '¿' in t or '¡' in t:
			u = [x for x in t if x not in ('¿', '¡')]
			out.append((s, u))
	return out


def evaluate(m, data, k=(1, 3, 5)):
	"""slow reference implementation, only for tuning on the dev split"""
	succ = {}
	for n in (2, 3, 4):
		key, pr, cx, bow = m.arpa[n]
		ctx = key >> np.uint64(16)
		for c, w, p in zip(ctx.tolist(), (key & np.uint64(0xffff)).tolist(), pr.tolist()):
			succ.setdefault((n, c), []).append((p, w))
	for v in succ.values():
		v.sort(reverse=True)
	bows = {(n, c): b for n in (2, 3, 4) for c, b in zip(m.arpa[n][2].tolist(), m.arpa[n][3].tolist())}
	sup = set((np.flatnonzero(m.flags) + FIRST_WORD).tolist())
	top_uni = [(m.p1[i], i) for i in range(FIRST_WORD, FIRST_WORD + 60) if i not in sup]
	hit, tot, ll = collections.Counter(), 0, 0.0
	for _, toks in data:
		e = encode(toks, m.ids)
		for i in range(1, len(e)):
			if e[i] in (COMMA, QOPEN, EOPEN, NUM):
				continue
			h = e[max(0, i - 3):i]
			if UNK in h:
				h = h[len(h) - h[::-1].index(UNK):]
			cand, mult = {}, 1.0
			for n in range(len(h) + 1, 1, -1):
				c = 0
				for x in h[len(h) - n + 1:]:
					c = c << 16 | x
				for p, w in succ.get((n, c), [])[:40]:
					if w not in cand and w not in sup:
						cand[w] = mult * p
				mult *= bows.get((n, c), 1.0)
			for p, w in top_uni:
				cand.setdefault(w, mult * p)
			best = sorted(cand, key=lambda w: -cand[w])[:max(k)]
			tot += 1
			for kk in k:
				hit[kk] += e[i] in best[:kk]
	return [round(100 * hit[x] / tot, 1) for x in k], tot


if __name__ == '__main__':
	ap = argparse.ArgumentParser()
	ap.add_argument('lang'); ap.add_argument('work'); ap.add_argument('out')
	ap.add_argument('--vocab', type=int, default=45000)
	ap.add_argument('--entries2', type=int, default=260000)
	ap.add_argument('--entries3', type=int, default=320000)
	ap.add_argument('--entries4', type=int, default=160000)
	ap.add_argument('--d', type=float, nargs=3, default=(0.75, 0.8, 0.85))
	ap.add_argument('--no-kn', action='store_true')
	ap.add_argument('--dev', action='store_true')
	ap.add_argument('--weights', default='')
	o = ap.parse_args()
	for kv in filter(None, o.weights.split(',')):
		k, v = kv.split('=')
		WEIGHTS[o.lang][k] = float(v)
	data = load(o.work, o.lang, 'train')
	data = [(s, t) for s, t in data if WEIGHTS[o.lang][s] > 0]
	# only the handwritten sentences are trusted to have such words in a harmless context
	blocked = load_blocked(o.lang)
	data = [(s, t) for s, t in data if s == 'chat' or not any(w in blocked for w in t)]
	words, uni, flags, ids = build_vocab(o.lang, data, o.vocab)
	m = train(o.lang, words, uni, flags, ids, without_marks(data), {2: o.entries2, 3: o.entries3, 4: o.entries4}, o.d, not o.no_kn)
	write(m, o.out)
	if o.dev:
		dev = load(o.work, o.lang, 'dev')
		for src in sorted(set(s for s, _ in dev)):
			print('  dev', src, evaluate(m, [x for x in dev if x[0] == src]))
