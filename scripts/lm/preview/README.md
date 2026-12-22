# Data for the web preview

- `es.json`, `en.json`: reduced versions of the models in the app (25 000 words with frequencies, 168 000 n-grams)
- `lm.js`: the same logic as the Java code, without dependencies

```html
<script src="lm.js"></script>
<script>
const es = TT9LM.loadModel(await (await fetch('es.json')).json());   // ~70 ms
es.next('estoy hasta los ', 8)                  // next words. The text before the cursor, or an array of words
es.candidates('2272', 'voy a la ', 8, true)     // words for the keys; true = correct one mistyped neighbouring key
</script>
```
`TT9LM.next(prevWords, k)` and `TT9LM.candidates(digits, prevWords, k, fuzzy)` use the last loaded model, or the one given to
`TT9LM.use(model)`. `candidates()` accepts only the keys 2-9. If it returns `[]`, or if the user wants a word that is not among
the 25 000, let them spell it in ABC mode. The first candidate is the one to show in the text field. The results are in their
basic text case: capitalize the first letter at the start of a sentence.

## Format
`{format: "tt9-lm-1", lang, keys: [letters of the keys 0-9], model: base64}`. The model is the same binary format as in the app,
see `scripts/lm/README.md`. After loading, `model.words[i]` is the i-th most frequent word and its probability is
`exp(-model.unigramCosts[i] / 16)`.

## Scoring
Costs are integers, -16 ln(probability): smaller is better.
```
context = the last 3 tokens of the sentence (start, comma, ¿, ¡, number, name, word); an unknown word clears it

cost(context, word):
  backoff = 0
  for n = 3, 2, 1:                     # skip the contexts that are not in the model
    if (last n tokens, word) is in the model: return backoff + its cost
    backoff += backoffCost(last n tokens)
  return min(backoff + unigramCost(word), 287)

next(context, k): the k words with the smallest cost(), without the ones flagged "do not suggest"

candidates(digits, context):
  exact       = words with these digits: cost
  completions = the 5 best longer words that start with these digits: cost + 24
  fuzzy       = the 4 best words with one different key, only from 3 digits on:
                cost + 80 (key at the side, above or below) or + 104 (diagonal)
  first = the best exact one; or the best fuzzy one, if it is cheaper; then all the rest by cost
  with only one digit: all letters of the key, cost(letter), but at most 140
```
## Differences from the app
The app has the full dictionary, 45 000 words and 740 000 n-grams in the model, and learns from the user. The preview does not
learn. The reduced models are 0.6-2.5 percentage points worse in the tests. `export.sh` checks that `lm.js` and the Java classes give
identical results for the same model: 6601 Spanish and 6676 English cases.
