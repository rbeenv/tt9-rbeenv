import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

import io.github.sspanak.tt9.db.words.FuzzyKeys;
import io.github.sspanak.tt9.db.words.FuzzyResult;
import io.github.sspanak.tt9.ime.mindreader.lm.*;

/**
 * Evaluates the real Java classes of the app against a simulation of what v5 did.
 * java LmEval es|en MODEL.bin REPO_DIR probes|next|words|compare FILE...
 * "compare" prints everything for lines of "text before[TAB]digits", see export_preview.py
 */
public class LmEval {
	static final String[] KEYS_ES = {"", "", "abcá", "defé", "ghií", "jkl", "mnñoó", "pqrs", "tuvúü", "wxyz"};
	static final String[] KEYS_EN = {"", "", "abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz"};
	static final HashMap<Character, Character> keys = new HashMap<>();
	static final HashMap<String, String> canonical = new HashMap<>();
	static final TreeMap<String, ArrayList<String>> dictionary = new TreeMap<>(); // sequence -> words, most frequent first
	static NextWordModel model;
	static String lang;

	static String digits(String word) {
		StringBuilder sb = new StringBuilder();
		for (char c : word.toLowerCase(Locale.ROOT).toCharArray()) {
			Character d = c == '\'' || c == '-' ? Character.valueOf('1') : keys.get(c);
			if (d == null) return null;
			sb.append(d);
		}
		return sb.toString();
	}

	static void loadDictionary(String repo) throws IOException {
		String[] layout = lang.equals("es") ? KEYS_ES : KEYS_EN;
		for (int i = 2; i < 10; i++) for (char c : layout[i].toCharArray()) keys.put(c, (char) ('0' + i));
		HashMap<String, ArrayList<String>> tmp = new HashMap<>();
		for (String line : Files.readAllLines(Path.of(repo, "app/languages/dictionaries/" + lang + "-utf8.csv"))) {
			String[] p = line.split("\t");
			String d = digits(p[0]);
			if (d == null) continue;
			tmp.computeIfAbsent(d, k -> new ArrayList<>()).add(String.format("%04d", p.length > 1 && !p[1].isEmpty() ? Integer.parseInt(p[1]) : 0) + p[0]);
			canonical.putIfAbsent(p[0].toLowerCase(Locale.ROOT), p[0]);
		}
		// the same order as in build-dictionaries.gradle
		tmp.forEach((d, words) -> {
			words.sort(Collections.reverseOrder());
			words.replaceAll(w -> w.substring(4));
			dictionary.put(d, words);
		});
	}

	/** What WordStore.getMany() returns: exact words, then longer ones, by length and "frequency" (the rank in the sequence) */
	static ArrayList<String> dbWords(String seq, int maxLonger) {
		ArrayList<String> result = new ArrayList<>(dictionary.getOrDefault(seq, new ArrayList<>()));
		int generations = seq.length() == 2 ? 1 : seq.length() <= 4 ? 2 : 10;
		ArrayList<String> sequences = new ArrayList<>();
		for (String s : dictionary.subMap(seq + "0", seq + "9999999999").keySet()) if (s.length() <= seq.length() + generations) sequences.add(s);
		sequences.sort(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
		ArrayList<Object[]> longer = new ArrayList<>();
		for (String s : sequences) {
			if (longer.size() >= maxLonger) break;
			ArrayList<String> words = dictionary.get(s);
			for (int i = 0; i < words.size(); i++) longer.add(new Object[]{words.get(i), words.size() - i});
		}
		longer.sort(Comparator.comparingInt((Object[] o) -> ((String) o[0]).length()).thenComparingInt(o -> -(int) o[1]));
		for (Object[] o : longer) result.add((String) o[0]);
		return result;
	}

	static List<String> v5Fuzzy(String seq, ArrayList<String> exact) {
		if (!FuzzyKeys.isLetterSequence(seq)) return exact;
		HashMap<String, Integer> freq = new HashMap<>();
		ArrayList<String> same = dictionary.getOrDefault(seq, new ArrayList<>());
		for (int i = 0; i < same.size(); i++) freq.put(same.get(i), same.size() - i);
		ArrayList<FuzzyKeys.Candidate> candidates = new ArrayList<>();
		for (FuzzyKeys.Variant v : FuzzyKeys.variants(seq)) {
			ArrayList<String> words = dbWords(v.sequence, 4);
			ArrayList<String> sameSeq = dictionary.getOrDefault(v.sequence, new ArrayList<>());
			for (String w : words) {
				int i = sameSeq.indexOf(w);
				candidates.add(new FuzzyKeys.Candidate(w, i >= 0 ? sameSeq.size() - i : 1, v.penalty));
			}
		}
		return FuzzyKeys.merge(exact, freq, candidates, seq.length(), Locale.ROOT);
	}

	//////////// v5 next word: N-grams of up to 4 tokens, only the most recent ones for an exactly matching context ////////////
	static final HashMap<String, LinkedHashSet<String>> v5 = new HashMap<>();

	static ArrayList<String> v5Tokens(String text) {
		ArrayList<String> t = new ArrayList<>(List.of("."));
		for (String w : text.toLowerCase(Locale.ROOT).split("\\s+")) {
			if (w.isEmpty()) continue;
			if (w.equals("¿") || w.equals("¡")) t.add("|");
			else if (w.equals("#")) t.add("#");
			else if (w.equals(",")) t.add(",");
			else t.add(canonical.containsKey(w) || w.contains("'") ? w : "∅");
		}
		return t;
	}

	static void v5Seed(String repo) throws IOException {
		int[] max = {5, 4, 3};
		try (ZipInputStream zip = new ZipInputStream(new FileInputStream(repo + "/app/languages/ngrams/" + lang + "-ngrams.zip"))) {
			zip.getNextEntry();
			BufferedReader r = new BufferedReader(new InputStreamReader(zip, StandardCharsets.UTF_8));
			for (String line; (line = r.readLine()) != null; ) {
				ArrayList<String> t = v5Tokens(line.replaceAll("([,¿¡])", " $1 ").replaceAll("[.!?…]", " "));
				int size = Math.min(4, t.size());
				if (size < 2 || t.contains("∅")) continue;
				List<String> last = t.subList(t.size() - size, t.size());
				LinkedHashSet<String> next = v5.computeIfAbsent(String.join(" ", last.subList(0, size - 1)), k -> new LinkedHashSet<>());
				next.remove(last.get(size - 1));
				next.add(last.get(size - 1));
				int limit = size == 2 ? 3000 : max[size - 2];
				while (next.size() > limit) next.remove(next.iterator().next());
			}
		}
	}

	static List<String> v5Next(String before) {
		ArrayList<String> t = v5Tokens(before);
		String last = t.get(t.size() - 1);
		if (last.equals(".") || last.equals(",") || last.equals("|") || last.equals("#")) return List.of();
		int size = Math.min(3, t.size());
		ArrayList<String> next = new ArrayList<>(v5.getOrDefault(String.join(" ", t.subList(t.size() - size, t.size())), new LinkedHashSet<>()));
		Collections.reverse(next);
		int limit = size <= 2 ? 5 : size == 3 ? 4 : 3;
		return next.subList(0, Math.min(limit, next.size()));
	}

	static int indexOf(List<String> list, String word) {
		for (int i = 0; i < list.size(); i++) if (list.get(i).equalsIgnoreCase(word)) return i;
		return 999;
	}

	static String text(List<String> tokens) {
		return String.join(" ", tokens).replace("#", "5") + " ";
	}

	static void next(Map<String, List<String[]>> tests) {
		System.out.printf("%-22s %7s | %-24s | %-24s%n", "next word, % correct", "words", "v5: top1 top3 top5 none", "v6: top1 top3 top5 none");
		tests.forEach((name, sentences) -> {
			int n = 0;
			int[][] hits = new int[2][4];
			for (String[] s : sentences) {
				for (int i = 0; i < s.length; i++) {
					if (s[i].length() == 1 && ",¿¡#".contains(s[i])) continue;
					String before = text(Arrays.asList(s).subList(0, i));
					n++;
					List<String> a = v5Next(String.join(" ", Arrays.asList(s).subList(0, i)));
					List<String> b = new ArrayList<>();
					for (NextWordModel.Candidate c : model.getNext(LmTokenizer.getContext(model, before, true), 8, null)) b.add(c.word);
					count(hits[0], indexOf(a, s[i]), a.isEmpty());
					count(hits[1], indexOf(b, s[i]), b.isEmpty());
				}
			}
			System.out.printf(Locale.ROOT, "%-22s %7d | %5.1f %5.1f %5.1f %5.1f  | %5.1f %5.1f %5.1f %5.1f%n", name, n,
				100. * hits[0][0] / n, 100. * hits[0][1] / n, 100. * hits[0][2] / n, 100. * hits[0][3] / n,
				100. * hits[1][0] / n, 100. * hits[1][1] / n, 100. * hits[1][2] / n, 100. * hits[1][3] / n);
		});
	}

	static void count(int[] h, int rank, boolean empty) {
		if (rank < 1) h[0]++;
		if (rank < 3) h[1]++;
		if (rank < 5) h[2]++;
		if (empty) h[3]++;
	}

	static void words(Map<String, List<String[]>> tests) {
		final int[] NO_CONTEXT = new int[0];
		tests.forEach((name, sentences) -> {
			Random rnd = new Random(42);
			int n = 0, nt = 0, broken = 0, keysV5 = 0, keysNew = 0, letters = 0;
			int[][] h = new int[3][4], t = new int[3][4];
			long time = 0, calls = 0, max = 0;
			for (String[] s : sentences) {
				for (int i = 0; i < s.length; i++) {
					String d = digits(s[i]);
					if (d == null || !WordRanker.isLetterSequence(d) || !canonical.containsKey(s[i])) continue;
					int[] context = LmTokenizer.getContext(model, text(Arrays.asList(s).subList(0, i)), true);

					ArrayList<String> db = d.length() == 1 ? singleLetters(d) : dbWords(d, 20);
					List<String> a = v5Fuzzy(d, db);
					List<String> b = WordRanker.rank(new LanguageMix(model, NO_CONTEXT), d, db, Map.of(), true).words;
					long start = System.nanoTime();
					List<String> c = WordRanker.rank(new LanguageMix(model, context), d, db, Map.of(), true).words;
					long took = System.nanoTime() - start;
					time += took; calls++; max = Math.max(max, took);
					n++;
					count(h[0], indexOf(a, s[i]), false);
					count(h[1], indexOf(b, s[i]), false);
					count(h[2], indexOf(c, s[i]), false);
					// a correctly typed word was replaced by one with a different key
					if (!c.isEmpty() && indexOf(c, s[i]) > 0 && !d.equals(digits(c.get(0))) && c.get(0).length() == d.length()) broken++;

					if (d.length() >= 3) {
						// how many keys, until the word is one of the first 3 suggestions
						letters += d.length();
						int ka = d.length(), kb = d.length();
						for (int k = 2; k < d.length() && (ka == d.length() || kb == d.length()); k++) {
							String part = d.substring(0, k);
							ArrayList<String> partDb = dbWords(part, 20);
							if (ka == d.length() && indexOf(v5Fuzzy(part, partDb), s[i]) < 3) ka = k;
							if (kb == d.length() && indexOf(WordRanker.rank(new LanguageMix(model, context), part, partDb, Map.of(), true).words, s[i]) < 3) kb = k;
						}
						keysV5 += ka;
						keysNew += kb;

						String typo = typo(d, rnd);
						ArrayList<String> typoDb = dbWords(typo, 20);
						nt++;
						count(t[0], indexOf(v5Fuzzy(typo, typoDb), s[i]), false);
						count(t[1], indexOf(WordRanker.rank(new LanguageMix(model, NO_CONTEXT), typo, typoDb, Map.of(), true).words, s[i]), false);
						count(t[2], indexOf(WordRanker.rank(new LanguageMix(model, context), typo, typoDb, Map.of(), true).words, s[i]), false);
					}
				}
			}
			System.out.printf(Locale.ROOT, "%-16s words %6d | all keys typed: first/top3  v5 %4.1f %4.1f | v6 no context %4.1f %4.1f | v6 %4.1f %4.1f (wrongly 'corrected' %.2f%%)%n", name, n,
				100. * h[0][0] / n, 100. * h[0][1] / n, 100. * h[1][0] / n, 100. * h[1][1] / n, 100. * h[2][0] / n, 100. * h[2][1] / n, 100. * broken / n);
			System.out.printf(Locale.ROOT, "%-16s words %6d | one wrong key:  first/top3  v5 %4.1f %4.1f | v6 no context %4.1f %4.1f | v6 %4.1f %4.1f%n", "", nt,
				100. * t[0][0] / nt, 100. * t[0][1] / nt, 100. * t[1][0] / nt, 100. * t[1][1] / nt, 100. * t[2][0] / nt, 100. * t[2][1] / nt);
			System.out.printf(Locale.ROOT, "%-16s keys needed until the word is in the top 3 (words of 3+ letters): v5 %.1f%%, v6 %.1f%% | rank(): mean %.3f ms, max %.1f ms%n", "",
				100. * keysV5 / letters, 100. * keysNew / letters, time / 1e6 / calls, max / 1e6);
		});
	}

	static ArrayList<String> singleLetters(String d) {
		ArrayList<String> r = new ArrayList<>();
		for (char c : (lang.equals("es") ? KEYS_ES : KEYS_EN)[d.charAt(0) - '0'].toCharArray()) r.add(lang.equals("en") && c == 'i' ? "I" : String.valueOf(c));
		return r;
	}

	static String typo(String d, Random rnd) {
		while (true) {
			int i = rnd.nextInt(d.length()), key = d.charAt(i) - '1';
			int dr = rnd.nextInt(3) - 1, dc = rnd.nextInt(3) - 1;
			if (dr != 0 && dc != 0 && rnd.nextInt(4) != 0) continue; // diagonal slips are rarer
			int r = key / 3 + dr, c = key % 3 + dc;
			if ((dr == 0 && dc == 0) || r < 0 || r > 2 || c < 0 || c > 2 || r * 3 + c == 0) continue;
			return d.substring(0, i) + (char) ('1' + r * 3 + c) + d.substring(i + 1);
		}
	}

	public static void main(String[] a) throws IOException {
		lang = a[0];
		System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
		loadDictionary(a[2]);
		for (int i = 0; i < 3; i++) {
			long start = System.nanoTime();
			try (InputStream in = new FileInputStream(a[1])) { model = NextWordModel.load(in); }
			model.setDigits(LmEval::digits);
			if (a[3].equals("next")) System.out.printf("model loaded in %d ms%n", (System.nanoTime() - start) / 1000000);
		}

		if (a[3].equals("probes")) {
			// lines: "previous words |" or "previous words | digits"
			for (String line : Files.readAllLines(Path.of(a[4]))) {
				String[] p = line.split("\\|", -1);
				if (p.length < 2) continue;
				int[] context = LmTokenizer.getContext(model, p[0], true);
				List<String> out = new ArrayList<>();
				String d = p[1].trim();
				if (d.isEmpty()) for (NextWordModel.Candidate c : model.getNext(context, 8, null)) out.add(c.word + ":" + c.cost);
				else out = WordRanker.rank(new LanguageMix(model, context), d, d.length() == 1 ? singleLetters(d) : dictionary.getOrDefault(d, new ArrayList<>()), Map.of(), true).words;
				System.out.println(p[0].trim() + " | " + d + " | " + String.join(" ", out.subList(0, Math.min(8, out.size()))));
			}
			return;
		}

		if (a[3].equals("compare")) {
			// use only the vocabulary of the model, because the web preview has no other dictionary
			HashMap<String, ArrayList<String>> vocabulary = new HashMap<>();
			try (DataInputStream in = new DataInputStream(new FileInputStream(a[1]))) {
				in.readInt(); in.readInt();
				byte[] blob = new byte[in.readInt()];
				in.readFully(blob);
				for (String word : new String(blob, StandardCharsets.UTF_8).split("\n")) vocabulary.computeIfAbsent(String.valueOf(digits(word)), k -> new ArrayList<>()).add(word);
			}
			for (String line : Files.readAllLines(Path.of(a[4]))) {
				String[] p = line.split("\t", -1);
				if (p[1].isEmpty()) {
					int[] context = LmTokenizer.getContext(model, p[0], true);
					StringBuilder sb = new StringBuilder();
					for (NextWordModel.Candidate c : model.getNext(context, 8, null)) sb.append(c.word).append(':').append(c.cost).append(' ');
					System.out.println(sb.toString().trim());
				} else {
					int[] context = LmTokenizer.getContext(model, LmTokenizer.removeCurrentWord(p[0]), true);
					System.out.println(String.join(" ", WordRanker.rank(new LanguageMix(model, context), p[1], p[1].length() == 1 ? singleLetters(p[1]) : vocabulary.getOrDefault(p[1], new ArrayList<>()), Map.of(), !p[2].isEmpty()).words));
				}
			}
			return;
		}

		v5Seed(a[2]);
		LinkedHashMap<String, List<String[]>> tests = new LinkedHashMap<>();
		for (int i = 4; i < a.length; i++) {
			for (String line : Files.readAllLines(Path.of(a[i]))) {
				String[] p = line.split("\t");
				tests.computeIfAbsent(p[0], k -> new ArrayList<>()).add(p[1].split(" "));
			}
		}
		if (a[3].equals("next")) next(tests); else words(tests);
	}
}
