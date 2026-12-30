# Language models for Spanish and English

`app/languages/ngrams/{es,en}-lm.bin` are static 4-gram models. They provide the next word suggestions, sort the words for the
typed keys by context and correct one mistyped key. The run-time code is in `ime/mindreader/lm` (plain Java). Languages
without a `-lm.bin` file, and the lite flavour, work as before.

## How to rebuild
```
python3 -m venv ENV && ENV/bin/pip install numpy wordfreq==3.1.1
ENV/bin/python prep.py  es CORPUS WORK            # clean, split into train/dev/test (about 1 min)
ENV/bin/python train.py es WORK WORK/es.bin       # about 30 s, the output is reproducible
sh eval.sh es WORK/es.bin next  WORK/es.chat.txt WORK/es.test.txt    # also: words, probes probes_es.txt
cp WORK/es.bin ../../app/languages/ngrams/es-lm.bin
PYTHON=ENV/bin/python sh preview/export.sh WORK OUT    # reduced models + lm.js for the web preview (needs node)
```
The same for `en`. Our own phrases are in `data/chat_*.txt`, `data/frases_chat.txt` and the templates of `gen_phrases.py`.
To teach the keyboard new expressions, add them there and rebuild. `data/blocked_*.txt` lists words that are never suggested,
`data/latam_es.txt` Latin American words that get a lower weight. `data/test_chat_*.txt` is only for testing: never copy
anything from there to the training phrases.

## Sources
The corpora are not in the repository. Treat them as untrusted data. `CORPUS` must contain:

| Files | Source | Licence | Used for |
|---|---|---|---|
| `dl/tat/spa-eng/spa.txt` | [Tatoeba](https://tatoeba.org) sentences, through [manythings.org/anki](http://www.manythings.org/anki/), 2018-05-13 (`spa-eng.zip`, sha256 `0c4fd782…`) | CC BY 2.0 | es, en |
| `dl/massive/1.1/data/{es-ES,en-US}.jsonl` | [Amazon MASSIVE 1.1](https://github.com/alexa/massive) (sha256 `4cba5faa…`) | CC BY 4.0 | es, en |
| `dl/cv/server/data/{es,en}/{sentence-collector,wiki.*}.txt` | [Mozilla Common Voice](https://github.com/common-voice/common-voice), commit `2dc53839…`. "wiki" are short extracts from Wikipedia | CC0 | es, en |
| `dl/tm1.json` | [Taskmaster-1](https://github.com/google-research-datasets/Taskmaster), self-dialogs, Google (sha256 `1e590ed0…`) | CC BY 4.0 | en |
| wordfreq 3.1.1 (Python package) | [wordfreq](https://github.com/rspeer/wordfreq), Robyn Speer | code Apache 2.0, data CC BY-SA 4.0 | word frequencies |
| `persona.json` (optional) | PersonaChat | not clear | **only as a test**, nothing of it is in the models |
| `data/*`, `gen_phrases.py` | written for this project | as the rest of the project | es, en |

The vocabulary comes from the dictionaries of the app, plus the standard English contractions. If the app is distributed,
keep this attribution with it; note the "share alike" condition of the wordfreq data.

## The model
Weighted counts (conversational sources count more, see `WEIGHTS` in `train.py`) -> interpolated Kneser-Ney style 4-gram
model -> pruning by how much every n-gram changes the probabilities -> back-off model. Sentences with blocked words are not
used, except for our own ones. Proper names are one common token: they are used as context, but never suggested as next words,
except for a few common ones.

`-lm.bin` format ("TLM1", big-endian). Costs are `round(-16 * ln(probability))`.
```
int magic "TLM1"; int V; int length; V words separated by \n, UTF-8, the most frequent first
V bytes: flags (1 = do not suggest, 2 = proper name); V bytes: unigram costs
for contexts of 1, 2 and 3 words:
  int contexts; int entries; int keyBytes; int sizeBytes
  varints: differences between the sorted context keys (16 bits per word, the most recent word in the highest bits)
  varints: number of next words for every context
  bytes: back-off cost + 32 for every context; uint16: IDs of the next words; bytes: their costs
```
IDs: 1 start of sentence, 2 comma, 3 `¿`, 4 `¡`, 5 number, 6 any proper name, 7... the words. An unknown word erases
everything before it. `LmTokenizer.java`, `prep.py` and `preview/lm.js` must follow the same rules.

## Evaluation
`eval.sh` runs the real classes of the app against a simulation of the previous version (v5). Test sets: 2 % of the
conversational corpora, chosen by hash, and ~150 handwritten chat messages per language. All near-duplicates of the test
sentences are removed from the training data, except for formulas of up to 3 words in our own phrases ("nos vemos pronto").

Next word, % correct among the first 1 / 3 / 5 suggestions:

| Test | words | v5 | v5: no suggestions | now | 
|---|---|---|---|---|
| es chat | 1188 | 3.2 / 4.8 / 5.3 | 81 % | 19.9 / 32.7 / 40.3 |
| es Tatoeba | 13556 | 2.1 / 3.1 / 3.3 | 85 % | 19.8 / 31.8 / 38.1 |
| en chat | 986 | 4.9 / 6.8 / 7.0 | 79 % | 25.2 / 38.8 / 47.5 |
| en Tatoeba | 12933 | 1.8 / 3.1 / 3.2 | 86 % | 24.2 / 37.8 / 44.4 |
| en Taskmaster | 9695 | 1.8 / 2.6 / 2.7 | 89 % | 26.3 / 39.9 / 46.6 |
| en PersonaChat (no such source in the training) | 24639 | 1.4 / 2.4 / 2.5 | 90 % | 17.5 / 26.3 / 32.0 |

Word being typed (chat tests), % first / among the first 3:

| | es v5 | es now | en v5 | en now |
|---|---|---|---|---|
| all keys correct | 92.2 / 99.8 | 96.0 / 99.8 | 92.6 / 99.8 | 98.7 / 100 |
| one neighbouring key wrong | 27.9 / 49.8 | 84.7 / 93.9 | 21.5 / 35.3 | 88.2 / 95.2 |
| keys needed until in the first 3 | 95.8 % | 53.3 % | 94.5 % | 50.9 % |

Both languages at the same time (`sh eval.sh es - mix ES_TESTS EN_TESTS`), chat tests, without switching. % first / among
the first 3, for the word being typed and for the next word:

| Selected | Text | typed: one language | typed: both | next: one language | next: both |
|---|---|---|---|---|---|
| es | es | 95.9 / 99.6 | 95.8 / 99.7 | 19.9 / 32.7 | 19.9 / 32.7 |
| es | en | 8.7 / 14.8 | 97.9 / 99.9 | 0.3 / 0.3 | 22.3 / 34.9 |
| en | es | 20.8 / 28.1 | 94.5 / 99.4 | 0.0 / 0.3 | 17.7 / 30.0 |
| en | en | 98.8 / 100 | 98.8 / 100 | 25.2 / 38.8 | 25.2 / 38.8 |

`LanguageMix` detects the language of the previous words with the two models, and gives a higher cost to the words of the less
likely one.

Read them with care: the chat tests and the training phrases have the same author, so they are optimistic; the
PersonaChat row is the most realistic one for text of a different kind. There is no such independent test for Spanish. The
mistakes are simulated, and v5 is a simulation, too. In 0.1-0.7 % of the correctly typed words, the first suggestion is a
wrong "correction"; the right word is still in the list.
