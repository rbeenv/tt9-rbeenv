# v6-ci 40895198: 1 pass, 26 fail, 1 error, 0 crashes

Android 14, es-ES, 186 s

| | Test | Suite | s | Problems |
|---|---|---|---|---|
| fail | fresh_install_defaults | fresh | 14.5 | the key '4' is not on the screen |
| pass | enable_english_in_settings | fresh | 11.8 |  |
| fail | keyboard_layout | fresh | 3.2 | missing: soft_key_toolbar_add_word<br>missing: soft_key_toolbar_edit_text<br>missing: soft_key_toolbar_voice_input<br>missing: soft_key_toolbar_show_emojis<br>missing: soft_key_toolbar_settings<br>missing: soft_key_toolbar_select_keyboard<br>missing: soft_key_custom_1<br>missing: soft_key_custom_2<br>missing: soft_key_custom_3<br>missing: soft_key_custom_4<br>missing: soft_key_numpad_backspace<br>missing: soft_key_lf4<br>missing: soft_key_shift<br>missing: soft_key_numpad_ok<br>missing: soft_key_1<br>missing: soft_key_2<br>missing: soft_key_3<br>missing: soft_key_4<br>missing: soft_key_5<br>missing: soft_key_6<br>missing: soft_key_7<br>missing: soft_key_8<br>missing: soft_key_9<br>missing: the space bar |
| fail | type_spanish | fresh | 4.8 | the key soft_key_lf4 is not on the screen |
| fail | next_word_hasta_los | fresh | 2.6 | the key '5' is not on the screen |
| fail | next_word_he | fresh | 1.8 | the key '4' is not on the screen |
| fail | next_word_probes_es | fresh | 26.1 | no next words after: ['estoy hasta los', 'he', 'buenos', 'buenas', 'muchas', 'por', 'te', 'nos vemos', 'hasta', 'me da igual', 'feliz', 'cómo estás', 'qué tal', 'voy a ir', 'tengo', 'no me lo', 'ya he llegado']<br>only 0 of 17 contexts show an expected word |
| fail | tap_next_word | fresh | 2.4 | the key '6' is not on the screen |
| fail | typo_tolerance | fresh | 2.5 | the key '2' is not on the screen |
| fail | fast_typing | fresh | 1.6 | the key '4' is not on the screen |
| fail | record_video | fresh | 3.1 | the key '4' is not on the screen |
| fail | left_keys | fresh | 3.5 | the key soft_key_custom_2 is not on the screen |
| fail | modes_cycle | fresh | 3.7 | the key soft_key_lf4 is not on the screen |
| fail | language_long_press | fresh | 3.6 | the key soft_key_lf4 is not on the screen |
| fail | type_english | fresh | 4.0 | the key soft_key_lf4 is not on the screen |
| fail | next_word_probes_en | fresh | 3.8 | the key soft_key_lf4 is not on the screen |
| fail | language_persists | fresh | 3.7 | the key soft_key_lf4 is not on the screen |
| fail | language_in_other_modes | fresh | 3.7 | the key soft_key_lf4 is not on the screen |
| fail | language_swipe_on_space (v6) | fresh | 3.5 | the key soft_key_lf4 is not on the screen |
| fail | symbol_panel_t9 (v6) | fresh | 3.3 | the key soft_key_lf4 is not on the screen |
| fail | symbol_panel_abc (v6) | fresh | 3.7 | the key soft_key_lf4 is not on the screen |
| fail | symbol_panel_123 (v6) | fresh | 3.2 | the key soft_key_lf4 is not on the screen |
| fail | emoji_key_opens_smileys (v6) | fresh | 3.2 | the key soft_key_lf4 is not on the screen |
| fail | landscape | fresh | 7.4 | the key soft_key_lf4 is not on the screen |
| fail | old_release_in_use | upgrade | 1.4 | the key '4' is not on the screen |
| error | install_over_old_release | upgrade | 6.4 | TypeError: 'NoneType' object is not subscriptable |
| fail | works_after_upgrade | upgrade | 8.2 | the key '4' is not on the screen |
| fail | symbols_after_upgrade (v6) | upgrade | 3.3 | the key soft_key_lf4 is not on the screen |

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

<img src="shots/fresh_install_defaults-first-open.png" width="200"> <img src="shots/fresh_install_defaults-at-the-end.png" width="200">

## enable_english_in_settings

Settings > Languages: turn English on, like the user did.

<img src="shots/enable_english_in_settings-list.png" width="200"> <img src="shots/enable_english_in_settings-english-on.png" width="200">

## keyboard_layout

The keyboard renders with the toolbar, the 4 left keys and the right column.

<img src="shots/keyboard_layout.png" width="200"> <img src="shots/keyboard_layout-at-the-end.png" width="200">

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

<img src="shots/works_after_upgrade.png" width="200"> <img src="shots/works_after_upgrade-at-the-end.png" width="200">

## symbols_after_upgrade

After the update: SYM.

<img src="shots/symbols_after_upgrade-at-the-end.png" width="200">
