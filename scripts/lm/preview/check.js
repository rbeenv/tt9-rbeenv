// Helper of export.sh. pack: TLM1 -> JSON; cases: make a list of test inputs; run: print the results of lm.js for them
const fs = require('fs'), path = require('path');
const [mode, ...args] = process.argv.slice(2);
const KEYS = {
	es: ['', '', 'abcá', 'defé', 'ghií', 'jkl', 'mnñoó', 'pqrs', 'tuvúü', 'wxyz'],
	en: ['', '', 'abc', 'def', 'ghI', 'jkl', 'mno', 'pqrs', 'tuv', 'wxyz'],
};

if (mode === 'pack') {
	const [lang, input, output] = args;
	// the most frequent words of the dictionary that are not in the model, because the preview has no database
	const bytes = fs.readFileSync(input), read = file => fs.readFileSync(path.join(__dirname, file), 'utf8');
	const known = new Set(bytes.subarray(12, 12 + bytes.readInt32BE(8)).toString().toLowerCase().split('\n'));
	read(`../data/blocked_${lang}.txt`).toLowerCase().split(/\s+/).forEach(w => known.add(w));
	const isTypeable = w => w.length > 2 && [...w].every(c => KEYS[lang].join('').toLowerCase().includes(c));
	const extra = read(`../../../app/languages/dictionaries/${lang}-utf8.csv`).split('\n').map(l => l.trim().split('\t'))
		.filter(([w]) => isTypeable(w.toLowerCase()) && !known.has(w.toLowerCase())).sort((a, b) => (b[1] || 0) - (a[1] || 0)).slice(0, 25000).map(l => l[0]).join(' ');
	fs.writeFileSync(output, JSON.stringify({format: 'tt9-lm-1', lang, keys: KEYS[lang], model: bytes.toString('base64'), extra}));
	process.exit();
}

// LmEval.java does not have the extra words
const model = require('./lm.js').loadModel({...JSON.parse(fs.readFileSync(args[0], 'utf8')), extra: ''});
if (mode === 'cases') {
	const out = [];
	const TRICKY = ['', ' ', '¿', 'Hola, ', 'Hola. ', 'hola ¿', '¡¡', 'son las 10:30 ', 'a 3€ ', 'xqzzk ', 'I’m ', "don't ", 'Madrid ', '🙂 ', 'vale 😂 ', 'ok...', 'a-b ', 'foo-', 'camión ', 'cami\u006f\u0301n ', 'uno; dos ', '1º ', 'x2 ', '— ', 'hola?? ', 'ÁRBOL ', 'i '];
	for (const t of TRICKY) for (const d of ['', '2', '4', '9', '43', '4663', '2272', '22722722722722727', '999', '5367']) out.push([t, d, 'f']);
	for (const file of args.slice(1)) {
		fs.readFileSync(file, 'utf8').split('\n').slice(0, 1200).forEach((line, n) => {
			const words = (line.split('\t')[1] || '').split(' ').filter(Boolean).map(w => w === '#' ? '7' : w);
			const i = n % (words.length || 1), before = words.slice(0, i).map(w => w + ' ').join('');
			out.push([before, '', '']);
			const id = words[i] ? model.getId(words[i]) : 0, d = id && model.digits[id - 7];
			if (!d || /1/.test(d)) return;
			out.push([before, d, 'f'], [before, d, ''], [before, d.slice(0, Math.ceil(d.length / 2)), 'f']);
			const p = n % d.length; // a mistyped key
			out.push([before, d.slice(0, p) + (d[p] === '9' ? '8' : Number(d[p]) + 1) + d.slice(p + 1), 'f']);
		});
	}
	console.log(out.map(c => c.join('\t')).join('\n'));
} else {
	for (const line of fs.readFileSync(args[1], 'utf8').replace(/\n$/, '').split('\n')) {
		const [before, digits, fuzzy] = line.split('\t');
		console.log(digits ? model.candidates(digits, before, 1000, !!fuzzy).join(' ') : model.getNext(model.getContext(before), 8).map(c => c.word + ':' + c.cost).join(' '));
	}
}
