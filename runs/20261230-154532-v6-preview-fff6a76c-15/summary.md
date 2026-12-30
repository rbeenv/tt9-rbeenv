# v6-preview fff6a76c: 5 pass, 0 fail, 0 error, 0 crashes

Android 14, es-ES, 158 s

| | Test | Suite | s | Problems |
|---|---|---|---|---|
| pass | fresh_install_defaults | features | 20.1 |  |
| pass | predictions_ready | features | 4.0 |  |
| pass | enable_english_in_settings | features | 9.0 |  |
| pass | qwerty_typing | features | 53.6 |  |
| pass | qwerty_switching | features | 38.2 |  |

## fresh_install_defaults (features)

Fresh install, nothing configured: which languages are there and does the mode key switch them?

<img src="shots/features-fresh_install_defaults-first-open.png" width="200"> <img src="shots/features-fresh_install_defaults-after-hold.png" width="200">

## predictions_ready (features)

How long after the dictionary has loaded the next word starts to be proposed.

<img src="shots/features-predictions_ready.png" width="200">

## enable_english_in_settings (features)

Settings > Languages: turn English on, like the user did.

<img src="shots/features-enable_english_in_settings-list.png" width="200"> <img src="shots/features-enable_english_in_settings-english-on.png" width="200">

## qwerty_typing (features)

Landscape: all letters, typed exactly as pressed, with suggestions, accents and predictions.

<img src="shots/features-qwerty_typing-empty.png" width="200"> <img src="shots/features-qwerty_typing-word.png" width="200"> <img src="shots/features-qwerty_typing-next.png" width="200">

## qwerty_switching (features)

From QWERTY to the numbers, the symbols and English; and T9 comes back in portrait.

<img src="shots/features-qwerty_switching-numbers.png" width="200"> <img src="shots/features-qwerty_switching-symbols.png" width="200"> <img src="shots/features-qwerty_switching-two-languages.png" width="200"> <img src="shots/features-qwerty_switching-english.png" width="200"> <img src="shots/features-qwerty_switching-portrait.png" width="200">
