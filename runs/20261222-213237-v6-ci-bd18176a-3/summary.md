# v6-ci bd18176a: 11 pass, 17 fail, 0 error, 0 crashes

Android 14, es-ES, 477 s

| | Test | Suite | s | Problems |
|---|---|---|---|---|
| fail | fresh_install_defaults | fresh | 18.9 | without touching the settings, holding the mode key does not give English: {'mode': 'T9', 'lang': '', 'status': '[ Español ]', 'suggestions': []} |
| pass | enable_english_in_settings | fresh | 10.6 |  |
| pass | keyboard_layout | fresh | 3.1 |  |
| fail | type_spanish | fresh | 4.6 | the key '4' is not on the screen |
| fail | next_word_hasta_los | fresh | 2.2 | the key '5' is not on the screen |
| fail | next_word_he | fresh | 7.7 | no participle in [] |
| fail | next_word_probes_es | fresh | 78.9 | no next words after: ['buenos', 'me da igual', 'cómo estás', 'voy a ir', 'ya he llegado'] |
| pass | tap_next_word | fresh | 4.9 |  |
| fail | typo_tolerance | fresh | 8.7 | como, 5 for 6: ['Clon', 'Almo', 'Alón', 'Alem', 'Aleo', 'Cuño']<br>hola, 8 for 5: ['Gota', 'Iota', 'Goza', 'Goya', 'Hoya', 'Rota'] |
| fail | fast_typing | fresh | 9.8 | lost or extra keys: 'Gol quetal estáshoy  A come en casa'<br>other keys than the ones pressed: 465 783825 37827469  2 2663 36 2272 instead of 4652 783 825 37827 469 82667 2 26637 36 2272 |
| pass | record_video | fresh | 21.2 |  |
| pass | left_keys | fresh | 13.0 |  |
| fail | modes_cycle | fresh | 18.2 | the cycle is ['T9', '123', 'ABC', 'T9'] |
| pass | language_long_press | fresh | 9.4 |  |
| pass | type_english | fresh | 15.7 |  |
| fail | next_word_probes_en | fresh | 49.7 | no next words after: ['i love you', 'let me know', 'i have to', 'on my way', "i don't know"]<br>only 6 of 11 contexts show an expected word |
| pass | language_persists | fresh | 7.2 |  |
| pass | language_in_other_modes | fresh | 12.6 |  |
| fail | language_swipe_on_space (v6) | fresh | 5.9 | swiping right: ['ES', 'ES']<br>swiping left: ['ES', 'ES']<br>the swipe wrote '  ' |
| fail | symbol_panel_t9 (v6) | fresh | 5.1 | SYM does not open the symbol panel |
| fail | symbol_panel_abc (v6) | fresh | 7.3 | SYM does not open the symbol panel |
| fail | symbol_panel_123 (v6) | fresh | 7.2 | SYM does not open the symbol panel |
| fail | emoji_key_opens_smileys (v6) | fresh | 4.6 | no panel; the suggestion bar shows ['🙂', '😀', '🤣', '🤓', '😎', '😛', '😉'] |
| fail | landscape | fresh | 8.9 | typing hola gives 'A' |
| pass | old_release_in_use | upgrade | 67.9 |  |
| pass | install_over_old_release | upgrade | 4.3 |  |
| fail | works_after_upgrade | upgrade | 24.7 | after 'hola' + space the bar shows [], not words<br>no "huevos" in [] |
| fail | symbols_after_upgrade (v6) | upgrade | 5.8 | SYM does not open the symbol panel |

## next_word_probes_es: 12 of 17 contexts show one of the expected words

| Context | Proposals | Expected ones found |
|---|---|---|
| estoy hasta los | huevos | huevos |
| he | comido · ido · trabajado · estado | comido, ido, estado |
| buenos |  | - |
| buenas | noches · tardes · costumbres · críticas | noches, tardes |
| muchas | gracias · felicidades · de · veces | gracias |
| por | favor · cierto · supuesto · el | favor |
| te | quiero · llamo · aviso · lo | quiero, llamo |
| nos vemos | mañana · luego · pronto | mañana, luego |
| hasta | luego · mañana · ahora · pronto | luego, mañana, ahora, pronto |
| me da igual |  | - |
| feliz | cumpleaños · navidad · aniversario · año | cumpleaños, año, navidad |
| cómo estás |  | - |
| qué tal | estás | estás |
| voy a ir |  | - |
| tengo | hambre · frío · que · una | que, hambre |
| no me lo | creo · digas · dijo | creo, digas |
| ya he llegado |  | - |

## next_word_probes_en: 6 of 11 contexts show one of the expected words

| Context | Proposals | Expected ones found |
|---|---|---|
| how are | you · ya · things | you |
| thank | you · god · goodness | you |
| see you | later · tomorrow · soon | later, tomorrow, soon |
| good | night · morning · luck · evening | morning, night, luck |
| i love you |  | - |
| let me know |  | - |
| i have to |  | - |
| on my way |  | - |
| what are you | saying · thinking · doing | doing |
| i don't know |  | - |
| do you want | some · to · one | to |

## fresh_install_defaults

Fresh install, nothing configured: which languages are there and does the mode key switch them?

<img src="shots/fresh_install_defaults-first-open.png" width="200"> <img src="shots/fresh_install_defaults-after-hold.png" width="200"> <img src="shots/fresh_install_defaults-at-the-end.png" width="200">

## enable_english_in_settings

Settings > Languages: turn English on, like the user did.

<img src="shots/enable_english_in_settings-list.png" width="200"> <img src="shots/enable_english_in_settings-english-on.png" width="200">

## keyboard_layout

The keyboard renders with the toolbar, the 4 left keys and the right column.

<img src="shots/keyboard_layout.png" width="200">

## type_spanish

hola / que tal / casa by digits, plus the proposals after the space.

<img src="shots/type_spanish-at-the-end.png" width="200">

## next_word_hasta_los

"estoy hasta los " proposes "huevos".

<img src="shots/next_word_hasta_los-at-the-end.png" width="200">

## next_word_he

"he " proposes participles (comido, ido, hecho...).

<img src="shots/next_word_he.png" width="200"> <img src="shots/next_word_he-at-the-end.png" width="200">

## next_word_probes_es

Proposals after everyday Spanish contexts.

<img src="shots/next_word_probes_es-estoy-hasta-los.png" width="200"> <img src="shots/next_word_probes_es-he.png" width="200"> <img src="shots/next_word_probes_es-buenos.png" width="200"> <img src="shots/next_word_probes_es-at-the-end.png" width="200">

## tap_next_word

Tapping a proposed next word writes it, and the chain goes on.

<img src="shots/tap_next_word.png" width="200">

## typo_tolerance

"como" with one neighbouring key pressed by mistake (2566 instead of 2666).

<img src="shots/typo_tolerance.png" width="200"> <img src="shots/typo_tolerance-at-the-end.png" width="200">

## fast_typing

A sentence with a tap every 80 ms: no key may get lost. Measures the time from finger-up to text.

<img src="shots/fast_typing.png" width="200"> <img src="shots/fast_typing-at-the-end.png" width="200">

## left_keys

Tap and hold of the 4 keys on the left (the defaults: SYM, ? …, ¿ ?, ¡ !).

<img src="shots/left_keys.png" width="200">

## modes_cycle

The mode key goes T9 -> Abc -> 123 -> T9 and each mode types.

<img src="shots/modes_cycle-123.png" width="200"> <img src="shots/modes_cycle-ABC.png" width="200"> <img src="shots/modes_cycle-T9.png" width="200"> <img src="shots/modes_cycle-at-the-end.png" width="200">

## language_long_press

Holding the mode key switches ES -> EN and back; the space bar shows it.

<img src="shots/language_long_press-hold-1.png" width="200"> <img src="shots/language_long_press-hold-2.png" width="200"> <img src="shots/language_long_press-hold-3.png" width="200">

## type_english

hello / the / how are in English.

<img src="shots/type_english-hello.png" width="200"> <img src="shots/type_english-the.png" width="200"> <img src="shots/type_english-how-are.png" width="200">

## next_word_probes_en

Proposals after everyday English contexts.

<img src="shots/next_word_probes_en-how-are.png" width="200"> <img src="shots/next_word_probes_en-thank.png" width="200"> <img src="shots/next_word_probes_en-see-you.png" width="200"> <img src="shots/next_word_probes_en-at-the-end.png" width="200">

## language_persists

English stays after hiding the keyboard, in the second field and in a new screen.

<img src="shots/language_persists.png" width="200">

## language_in_other_modes

Holding the mode key also works in ABC, and does nothing odd in 123.

<img src="shots/language_in_other_modes-ABC.png" width="200"> <img src="shots/language_in_other_modes-123.png" width="200">

## language_swipe_on_space

Swiping on the space bar changes the language, without writing anything.

<img src="shots/language_swipe_on_space-right.png" width="200"> <img src="shots/language_swipe_on_space-left.png" width="200"> <img src="shots/language_swipe_on_space-at-the-end.png" width="200">

## symbol_panel_t9

SYM in T9 mode: write symbols, delete, go through the tabs, come back.

<img src="shots/symbol_panel_t9-no-panel.png" width="200"> <img src="shots/symbol_panel_t9-at-the-end.png" width="200">

## symbol_panel_abc

SYM in ABC mode.

<img src="shots/symbol_panel_abc-no-panel.png" width="200"> <img src="shots/symbol_panel_abc-at-the-end.png" width="200">

## symbol_panel_123

SYM in 123 mode.

<img src="shots/symbol_panel_123-no-panel.png" width="200"> <img src="shots/symbol_panel_123-at-the-end.png" width="200">

## emoji_key_opens_smileys

The smiley of the toolbar opens the smileys tab of the panel.

<img src="shots/emoji_key_opens_smileys.png" width="200"> <img src="shots/emoji_key_opens_smileys-at-the-end.png" width="200">

## landscape

Landscape: it does not crash and it types.

<img src="shots/landscape.png" width="200"> <img src="shots/landscape-at-the-end.png" width="200">

## old_release_in_use

The current public release, installed and used for a while: English on, some text.

<img src="shots/old_release_in_use-list.png" width="200"> <img src="shots/old_release_in_use-english-on.png" width="200"> <img src="shots/old_release_in_use-in-use.png" width="200">

## works_after_upgrade

After the update: typing, next word, languages.

<img src="shots/works_after_upgrade.png" width="200"> <img src="shots/works_after_upgrade-hola.png" width="200"> <img src="shots/works_after_upgrade-at-the-end.png" width="200">

## symbols_after_upgrade

After the update: SYM.

<img src="shots/symbols_after_upgrade-no-panel.png" width="200"> <img src="shots/symbols_after_upgrade-at-the-end.png" width="200">
