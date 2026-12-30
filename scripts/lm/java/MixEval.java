import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import io.github.sspanak.tt9.ime.mindreader.lm.*;

/**
 * Evaluates typing in two languages at the same time, without switching between them (LanguageMix).
 * java MixEval REPO_DIR ES_TESTS EN_TESTS
 */
public class MixEval {
	static final String[] LANGS = {"es", "en"};

	static String percent(int[] h, int n) {
		return String.format(Locale.ROOT, "%5.1f %5.1f", 100. * h[0] / n, 100. * h[1] / n);
	}

	public static void main(String[] a) throws IOException {
		System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
		System.out.println("% first / among the first 3. 'alone' = only the selected language, 'mix' = both");
		for (int primary = 0; primary < 2; primary++) {
			LmEval.lang = LANGS[primary];
			LmEval.dictionary.clear();
			LmEval.canonical.clear();
			LmEval.keys.clear();
			LmEval.loadDictionary(a[0]);
			for (char[] accent : new char[][]{{'á', '2'}, {'é', '3'}, {'í', '4'}, {'ñ', '6'}, {'ó', '6'}, {'ú', '8'}, {'ü', '8'}}) LmEval.keys.put(accent[0], accent[1]);

			NextWordModel[] models = new NextWordModel[2];
			for (int i = 0; i < 2; i++) {
				try (InputStream in = new FileInputStream(a[0] + "/app/languages/ngrams/" + LANGS[i] + "-lm.bin")) { models[i] = NextWordModel.load(in); }
				models[i].setDigits(LmEval::digits);
			}

			for (int test = 0; test < 2; test++) {
				LinkedHashMap<String, List<String[]>> tests = new LinkedHashMap<>();
				for (String line : Files.readAllLines(Path.of(a[1 + test]))) {
					String[] p = line.split("\t");
					tests.computeIfAbsent(p[0], k -> new ArrayList<>()).add(p[1].split(" "));
				}
				for (Map.Entry<String, List<String[]>> e : tests.entrySet()) run(models[primary], models[1 - primary], primary, test, e.getKey(), e.getValue());
			}
		}
	}

	static void run(NextWordModel primary, NextWordModel secondary, int p, int t, String name, List<String[]> sentences) {
		int n = 0, m = 0;
		int[][] next = new int[2][4], typed = new int[2][4], start = new int[2][4];
		int s0 = 0;
		HashMap<String, Integer> broken = new HashMap<>();
		for (String[] s : sentences.subList(0, Math.min(1500, sentences.size()))) {
			for (int i = 0; i < s.length; i++) {
				if (s[i].length() == 1 && ",¿¡#".contains(s[i])) continue;
				String before = LmEval.text(Arrays.asList(s).subList(0, i));
				LanguageMix[] mixes = {new LanguageMix(primary, null, before, true), new LanguageMix(primary, secondary, before, true)};
				String d = LmEval.digits(s[i]);
				boolean isWord = d != null && WordRanker.isLetterSequence(d);
				n++;
				if (isWord) m++;
				if (isWord && i < 2) s0++;
				ArrayList<String> db = !isWord ? null : d.length() == 1 ? LmEval.singleLetters(d) : LmEval.dbWords(d, 20);
				int[] ranks = new int[2];
				for (int k = 0; k < 2; k++) {
					List<String> words = new ArrayList<>();
					for (NextWordModel.Candidate c : mixes[k].getNext(8, null)) words.add(c.word);
					LmEval.count(next[k], LmEval.indexOf(words, s[i]), false);
					if (!isWord) continue;
					words = WordRanker.rank(mixes[k], d, db, Map.of(), true).words;
					ranks[k] = LmEval.indexOf(words, s[i]);
					LmEval.count(typed[k], ranks[k], false);
					if (i < 2) LmEval.count(start[k], ranks[k], false);
					if (k == 1 && p == t && ranks[0] == 0 && ranks[1] > 0) broken.merge(s[i] + ">" + words.get(0), 1, Integer::sum);
				}
			}
		}
		System.out.printf(Locale.ROOT, "selected %s, text %s %-10s | next word: alone %s, mix %s | typed: alone %s, mix %s | first 2 words: alone %s, mix %s%n", LANGS[p], LANGS[t], name,
			percent(next[0], n), percent(next[1], n), percent(typed[0], m), percent(typed[1], m), percent(start[0], s0), percent(start[1], s0));
		if (p == t) {
			ArrayList<String> worst = new ArrayList<>(broken.keySet());
			worst.sort((x, y) -> broken.get(y) - broken.get(x));
			System.out.println("   worse than alone: " + broken.values().stream().mapToInt(x -> x).sum() + " " + worst.subList(0, Math.min(14, worst.size())));
		}
	}
}
