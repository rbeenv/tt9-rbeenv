# v6-ci 3e77a3ee: 0 pass, 27 fail, 1 error, 0 crashes

Android 14, es-ES, 1126 s

| | Test | Suite | s | Problems |
|---|---|---|---|---|
| fail | fresh_install_defaults | fresh | 27.1 | the keyboard does not appear |
| fail | enable_english_in_settings | fresh | 41.2 | the keyboard does not appear |
| fail | keyboard_layout | fresh | 24.8 | the keyboard does not appear |
| fail | type_spanish | fresh | 24.8 | the keyboard does not appear |
| fail | next_word_hasta_los | fresh | 24.8 | the keyboard does not appear |
| fail | next_word_he | fresh | 24.9 | the keyboard does not appear |
| fail | next_word_probes_es | fresh | 416.6 | no next words after: ['estoy hasta los', 'he', 'buenos', 'buenas', 'muchas', 'por', 'te', 'nos vemos', 'hasta', 'me da igual', 'feliz', 'cómo estás', 'qué tal', 'voy a ir', 'tengo', 'no me lo', 'ya he llegado']<br>only 0 of 17 contexts show an expected word |
| fail | tap_next_word | fresh | 24.7 | the keyboard does not appear |
| fail | typo_tolerance | fresh | 24.9 | the keyboard does not appear |
| fail | fast_typing | fresh | 24.8 | the keyboard does not appear |
| fail | record_video | fresh | 24.9 | the keyboard does not appear |
| fail | left_keys | fresh | 24.9 | the keyboard does not appear |
| fail | modes_cycle | fresh | 24.8 | the keyboard does not appear |
| fail | language_long_press | fresh | 24.9 | the keyboard does not appear |
| fail | type_english | fresh | 24.8 | the keyboard does not appear |
| fail | next_word_probes_en | fresh | 24.9 | the keyboard does not appear |
| fail | language_persists | fresh | 24.9 | the keyboard does not appear |
| fail | language_in_other_modes | fresh | 24.8 | the keyboard does not appear |
| fail | language_swipe_on_space (v6) | fresh | 24.8 | the keyboard does not appear |
| fail | symbol_panel_t9 (v6) | fresh | 24.8 | the keyboard does not appear |
| fail | symbol_panel_abc (v6) | fresh | 24.8 | the keyboard does not appear |
| fail | symbol_panel_123 (v6) | fresh | 24.7 | the keyboard does not appear |
| fail | emoji_key_opens_smileys (v6) | fresh | 24.8 | the keyboard does not appear |
| fail | landscape | fresh | 29.2 | the keyboard does not appear |
| fail | old_release_in_use | upgrade | 25.4 | the keyboard does not appear |
| error | install_over_old_release | upgrade | 4.9 | TypeError: 'NoneType' object is not subscriptable |
| fail | works_after_upgrade | upgrade | 25.3 | the keyboard does not appear |
| fail | symbols_after_upgrade (v6) | upgrade | 25.4 | the keyboard does not appear |

## next_word_probes_es: 0 of 17 contexts show one of the expected words

| Context | Proposals | Expected ones found |
|---|---|---|
| estoy hasta los |  | - |
| he |  | - |
| buenos |  | - |
| buenas |  | - |
| muchas |  | - |
| por |  | - |
| te |  | - |
| nos vemos |  | - |
| hasta |  | - |
| me da igual |  | - |
| feliz |  | - |
| cómo estás |  | - |
| qué tal |  | - |
| voy a ir |  | - |
| tengo |  | - |
| no me lo |  | - |
| ya he llegado |  | - |

## fresh_install_defaults

Fresh install, nothing configured: which languages are there and does the mode key switch them?

<img src="shots/fresh_install_defaults-at-the-end.png" width="200">

## enable_english_in_settings

Settings > Languages: turn English on, like the user did.

<img src="shots/enable_english_in_settings-list.png" width="200"> <img src="shots/enable_english_in_settings-english-on.png" width="200"> <img src="shots/enable_english_in_settings-at-the-end.png" width="200">

## keyboard_layout

The keyboard renders with the toolbar, the 4 left keys and the right column.

<img src="shots/keyboard_layout-at-the-end.png" width="200">

## type_spanish

hola / que tal / casa by digits, plus the proposals after the space.

<img src="shots/type_spanish-at-the-end.png" width="200">

## next_word_hasta_los

"estoy hasta los " proposes "huevos".

<img src="shots/next_word_hasta_los-at-the-end.png" width="200">

## next_word_he

"he " proposes participles (comido, ido, hecho...).

<img src="shots/next_word_he-at-the-end.png" width="200">

## next_word_probes_es

Proposals after everyday Spanish contexts.

<img src="shots/next_word_probes_es-estoy-hasta-los.png" width="200"> <img src="shots/next_word_probes_es-he.png" width="200"> <img src="shots/next_word_probes_es-buenos.png" width="200"> <img src="shots/next_word_probes_es-at-the-end.png" width="200">

## tap_next_word

Tapping a proposed next word writes it, and the chain goes on.

<img src="shots/tap_next_word-at-the-end.png" width="200">

## typo_tolerance

"como" with one neighbouring key pressed by mistake (2566 instead of 2666).

<img src="shots/typo_tolerance-at-the-end.png" width="200">

## fast_typing

A sentence with a tap every 80 ms: no key may get lost. Measures the time from finger-up to text.

<img src="shots/fast_typing-at-the-end.png" width="200">

## record_video

A short video of a sentence being typed.

<img src="shots/record_video-at-the-end.png" width="200">

## left_keys

Tap and hold of the 4 keys on the left (the defaults: SYM, ? …, ¿ ?, ¡ !).

<img src="shots/left_keys-at-the-end.png" width="200">

## modes_cycle

The mode key goes T9 -> Abc -> 123 -> T9 and each mode types.

<img src="shots/modes_cycle-at-the-end.png" width="200">

## language_long_press

Holding the mode key switches ES -> EN and back; the space bar shows it.

<img src="shots/language_long_press-at-the-end.png" width="200">

## type_english

hello / the / how are in English.

<img src="shots/type_english-at-the-end.png" width="200">

## next_word_probes_en

Proposals after everyday English contexts.

<img src="shots/next_word_probes_en-at-the-end.png" width="200">

## language_persists

English stays after hiding the keyboard, in the second field and in a new screen.

<img src="shots/language_persists-at-the-end.png" width="200">

## language_in_other_modes

Holding the mode key also works in ABC, and does nothing odd in 123.

<img src="shots/language_in_other_modes-at-the-end.png" width="200">

## language_swipe_on_space

Swiping on the space bar changes the language, without writing anything.

<img src="shots/language_swipe_on_space-at-the-end.png" width="200">

## symbol_panel_t9

SYM in T9 mode: write symbols, delete, go through the tabs, come back.

<img src="shots/symbol_panel_t9-at-the-end.png" width="200">

## symbol_panel_abc

SYM in ABC mode.

<img src="shots/symbol_panel_abc-at-the-end.png" width="200">

## symbol_panel_123

SYM in 123 mode.

<img src="shots/symbol_panel_123-at-the-end.png" width="200">

## emoji_key_opens_smileys

The smiley of the toolbar opens the smileys tab of the panel.

<img src="shots/emoji_key_opens_smileys-at-the-end.png" width="200">

## landscape

Landscape: it does not crash and it types.

<img src="shots/landscape-at-the-end.png" width="200">

## old_release_in_use

The current public release, installed and used for a while: English on, some text.

<img src="shots/old_release_in_use-at-the-end.png" width="200">

## install_over_old_release

The new APK installs over the release and nothing is lost.

<img src="shots/install_over_old_release-at-the-end.png" width="200">

## works_after_upgrade

After the update: typing, next word, languages.

<img src="shots/works_after_upgrade-at-the-end.png" width="200">

## symbols_after_upgrade

After the update: SYM.

<img src="shots/symbols_after_upgrade-at-the-end.png" width="200">
