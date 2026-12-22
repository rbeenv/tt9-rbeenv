# v6-ci 4222092f: 19 pass, 20 fail, 0 error, 0 crashes

Android 14, es-ES, 484 s

| | Test | Suite | s | Problems |
|---|---|---|---|---|
| fail | fresh_install_defaults | features | 19.0 | without touching the settings, holding the mode key does not give English: {'mode': 'T9', 'lang': '', 'status': '[ Español ]', 'suggestions': []} |
| fail | predictions_ready | features | 22.0 | nothing is proposed for 20.9 s after the dictionary has loaded |
| pass | enable_english_in_settings | features | 10.9 |  |
| pass | left_keys | features | 18.1 |  |
| fail | modes_cycle | features | 19.8 | the cycle is ['T9', '123', 'ABC', 'T9'] |
| pass | language_long_press | features | 10.2 |  |
| pass | language_hold_like_a_finger | features | 32.9 |  |
| pass | language_persists | features | 10.7 |  |
| pass | language_in_other_modes | features | 13.7 |  |
| fail | language_tap_then_hold | features | 7.2 | tap + hold: still ES (after the tap the mode is 123) |
| pass | language_with_app_hint | features | 6.0 |  |
| fail | language_swipe_on_space (v6) | features | 6.5 | swiping right: ['ES', 'ES']<br>swiping left: ['ES', 'ES']<br>the swipe wrote '  ' |
| fail | symbol_panel_t9 (v6) | features | 9.8 | SYM does not open the symbol panel |
| fail | symbol_panel_abc (v6) | features | 8.0 | SYM does not open the symbol panel |
| fail | symbol_panel_123 (v6) | features | 7.7 | SYM does not open the symbol panel |
| fail | emoji_key_opens_smileys (v6) | features | 5.1 | no panel; the suggestion bar shows ['🙂', '😀', '🤣', '🤓', '😎', '😛', '😉'] |
| fail | landscape | features | 22.2 | typing hola, 4 s later, gives '' |
| fail | predictions_survive_a_kill | features | 86.8 | after the kill: no next word is proposed after 60 s |
| fail | fresh_install_defaults | typing | 27.0 | without touching the settings, holding the mode key does not give English: {'mode': 'T9', 'lang': '', 'status': '[ Español ]', 'suggestions': []} |
| fail | predictions_ready | typing | 34.7 | nothing is proposed for 32.4 s after the dictionary has loaded |
| pass | enable_english_in_settings | typing | 14.3 |  |
| pass | keyboard_layout | typing | 3.7 |  |
| fail | type_spanish | typing | 21.3 | typed 'hola', got 'A '<br>'hola': not the first proposal: [('hola', None, ['A', 'B', 'C', 'Á'])]<br>after 'hola' + space the bar shows [], not words |
| pass | next_word_hasta_los | typing | 5.2 |  |
| pass | next_word_he | typing | 4.7 |  |
| fail | next_word_probes_es | typing | 90.9 | no next words after: ['me da igual', 'cómo estás', 'voy a ir', 'ya he llegado'] |
| pass | tap_next_word | typing | 5.9 |  |
| fail | typo_tolerance | typing | 10.9 | como, 5 for 6: ['Clon', 'Almo', 'Alón', 'Alem', 'Aleo', 'Cuño']<br>hola, 8 for 5: ['Gota', 'Iota', 'Goza', 'Goya', 'Hoya', 'Rota'] |
| fail | fast_typing_80ms | typing | 11.7 | lost or extra keys: ' Que vaestás in A con casa'<br>other keys than the ones pressed:  783 8237827 46 2 266 2272 instead of 4652 783 825 37827 469 82667 2 26637 36 2272 |
| pass | fast_typing_150ms | typing | 12.8 |  |
| pass | typing_soak | typing | 73.7 |  |
| pass | record_video | typing | 21.8 |  |
| pass | first_switch_to_english | typing | 28.7 |  |
| pass | type_english | typing | 19.6 |  |
| fail | next_word_probes_en | typing | 59.0 | no next words after: ['i love you', 'let me know', 'i have to', 'on my way', "i don't know"]<br>only 6 of 11 contexts show an expected word |
| pass | old_release_in_use | upgrade | 85.3 |  |
| pass | install_over_old_release | upgrade | 4.4 |  |
| fail | works_after_upgrade | upgrade | 93.5 | after the update nothing is proposed for 72.3 s |
| fail | symbols_after_upgrade (v6) | upgrade | 5.5 | SYM does not open the symbol panel |

## next_word_probes_es: 13 of 17 contexts show one of the expected words

| Context | Proposals | Expected ones found |
|---|---|---|
| estoy hasta los | huevos | huevos |
| he | comido · ido · trabajado · estado | comido, ido, estado |
| buenos | días · aires · resultados · profesionales | días |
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
| thank | you · god · goodness · thank | you |
| see you | later · tomorrow · soon | later, tomorrow, soon |
| good | night · morning · luck · evening | morning, night, luck |
| i love you |  | - |
| let me know |  | - |
| i have to |  | - |
| on my way |  | - |
| what are you | saying · thinking · doing | doing |
| i don't know |  | - |
| do you want | some · to · one | to |

## fresh_install_defaults (features)

Fresh install, nothing configured: which languages are there and does the mode key switch them?

<img src="shots/features-fresh_install_defaults-first-open.png" width="200"> <img src="shots/features-fresh_install_defaults-after-hold.png" width="200"> <img src="shots/features-fresh_install_defaults-at-the-end.png" width="200">

## predictions_ready (features)

How long after the dictionary has loaded the next word starts to be proposed.

<img src="shots/features-predictions_ready.png" width="200"> <img src="shots/features-predictions_ready-at-the-end.png" width="200">

## enable_english_in_settings (features)

Settings > Languages: turn English on, like the user did.

<img src="shots/features-enable_english_in_settings-list.png" width="200"> <img src="shots/features-enable_english_in_settings-english-on.png" width="200">

## left_keys (features)

Tap and hold of the 4 keys on the left (the defaults: SYM, ? …, ¿ ?, ¡ !).

<img src="shots/features-left_keys.png" width="200">

## modes_cycle (features)

The mode key goes T9 -> Abc -> 123 -> T9 and each mode types.

<img src="shots/features-modes_cycle-123.png" width="200"> <img src="shots/features-modes_cycle-ABC.png" width="200"> <img src="shots/features-modes_cycle-T9.png" width="200"> <img src="shots/features-modes_cycle-at-the-end.png" width="200">

## language_long_press (features)

Holding the mode key switches ES -> EN and back; the space bar shows it.

<img src="shots/features-language_long_press-hold-1.png" width="200"> <img src="shots/features-language_long_press-hold-2.png" width="200"> <img src="shots/features-language_long_press-hold-3.png" width="200">

## language_persists (features)

English stays after hiding the keyboard, in the second field and in a new screen.

<img src="shots/features-language_persists.png" width="200">

## language_in_other_modes (features)

Holding the mode key also works in ABC, and does nothing odd in 123.

<img src="shots/features-language_in_other_modes-ABC.png" width="200"> <img src="shots/features-language_in_other_modes-123.png" width="200">

## language_tap_then_hold (features)

Someone touches the globe (a tap: the mode changes) and then holds it: does the language change?

<img src="shots/features-language_tap_then_hold.png" width="200"> <img src="shots/features-language_tap_then_hold-at-the-end.png" width="200">

## language_swipe_on_space (features)

Swiping on the space bar changes the language, without writing anything.

<img src="shots/features-language_swipe_on_space-right.png" width="200"> <img src="shots/features-language_swipe_on_space-left.png" width="200"> <img src="shots/features-language_swipe_on_space-at-the-end.png" width="200">

## symbol_panel_t9 (features)

SYM in T9 mode: write symbols, delete, go through the tabs, come back.

<img src="shots/features-symbol_panel_t9-no-panel.png" width="200"> <img src="shots/features-symbol_panel_t9-at-the-end.png" width="200">

## symbol_panel_abc (features)

SYM in ABC mode.

<img src="shots/features-symbol_panel_abc-no-panel.png" width="200"> <img src="shots/features-symbol_panel_abc-at-the-end.png" width="200">

## symbol_panel_123 (features)

SYM in 123 mode.

<img src="shots/features-symbol_panel_123-no-panel.png" width="200"> <img src="shots/features-symbol_panel_123-at-the-end.png" width="200">

## emoji_key_opens_smileys (features)

The smiley of the toolbar opens the smileys tab of the panel.

<img src="shots/features-emoji_key_opens_smileys.png" width="200"> <img src="shots/features-emoji_key_opens_smileys-at-the-end.png" width="200">

## landscape (features)

Landscape: it does not crash and it types.

<img src="shots/features-landscape.png" width="200"> <img src="shots/features-landscape-at-the-end.png" width="200">

## predictions_survive_a_kill (features)

Android kills the keyboard right after it has learned its n-grams: are they still there afterwards?

<img src="shots/features-predictions_survive_a_kill.png" width="200"> <img src="shots/features-predictions_survive_a_kill-at-the-end.png" width="200">

## fresh_install_defaults (typing)

Fresh install, nothing configured: which languages are there and does the mode key switch them?

<img src="shots/typing-fresh_install_defaults-first-open.png" width="200"> <img src="shots/typing-fresh_install_defaults-after-hold.png" width="200"> <img src="shots/typing-fresh_install_defaults-at-the-end.png" width="200">

## predictions_ready (typing)

How long after the dictionary has loaded the next word starts to be proposed.

<img src="shots/typing-predictions_ready.png" width="200"> <img src="shots/typing-predictions_ready-at-the-end.png" width="200">

## enable_english_in_settings (typing)

Settings > Languages: turn English on, like the user did.

<img src="shots/typing-enable_english_in_settings-list.png" width="200"> <img src="shots/typing-enable_english_in_settings-english-on.png" width="200">

## keyboard_layout (typing)

The keyboard renders with the toolbar, the 4 left keys and the right column.

<img src="shots/typing-keyboard_layout.png" width="200">

## type_spanish (typing)

hola / que tal / casa by digits, plus the proposals after the space.

<img src="shots/typing-type_spanish-hola.png" width="200"> <img src="shots/typing-type_spanish-que-tal.png" width="200"> <img src="shots/typing-type_spanish-casa.png" width="200"> <img src="shots/typing-type_spanish-at-the-end.png" width="200">

## next_word_hasta_los (typing)

"estoy hasta los " proposes "huevos".

<img src="shots/typing-next_word_hasta_los.png" width="200">

## next_word_he (typing)

"he " proposes participles (comido, ido, hecho...).

<img src="shots/typing-next_word_he.png" width="200">

## next_word_probes_es (typing)

Proposals after everyday Spanish contexts.

<img src="shots/typing-next_word_probes_es-estoy-hasta-los.png" width="200"> <img src="shots/typing-next_word_probes_es-he.png" width="200"> <img src="shots/typing-next_word_probes_es-buenos.png" width="200"> <img src="shots/typing-next_word_probes_es-at-the-end.png" width="200">

## tap_next_word (typing)

Tapping a proposed next word writes it, and the chain goes on.

<img src="shots/typing-tap_next_word.png" width="200">

## typo_tolerance (typing)

"como" with one neighbouring key pressed by mistake (2566 instead of 2666).

<img src="shots/typing-typo_tolerance.png" width="200"> <img src="shots/typing-typo_tolerance-at-the-end.png" width="200">

## fast_typing_80ms (typing)

A sentence with a tap every 80 ms: no key may get lost. Measures the time from finger-up to text.

<img src="shots/typing-fast_typing_80ms.png" width="200"> <img src="shots/typing-fast_typing_80ms-at-the-end.png" width="200">

## fast_typing_150ms (typing)

The same at the speed of a quick person.

<img src="shots/typing-fast_typing_150ms.png" width="200">

## first_switch_to_english (typing)

The first time in English, in the same field: does it propose the next word without leaving the field?

<img src="shots/typing-first_switch_to_english.png" width="200">

## type_english (typing)

hello / the / how are in English.

<img src="shots/typing-type_english-hello.png" width="200"> <img src="shots/typing-type_english-the.png" width="200"> <img src="shots/typing-type_english-how-are.png" width="200">

## next_word_probes_en (typing)

Proposals after everyday English contexts.

<img src="shots/typing-next_word_probes_en-how-are.png" width="200"> <img src="shots/typing-next_word_probes_en-thank.png" width="200"> <img src="shots/typing-next_word_probes_en-see-you.png" width="200"> <img src="shots/typing-next_word_probes_en-at-the-end.png" width="200">

## old_release_in_use (upgrade)

The current public release, installed and used for a while: English on, some text.

<img src="shots/upgrade-old_release_in_use-list.png" width="200"> <img src="shots/upgrade-old_release_in_use-english-on.png" width="200"> <img src="shots/upgrade-old_release_in_use-in-use.png" width="200">

## works_after_upgrade (upgrade)

After the update: typing, next word, languages.

<img src="shots/upgrade-works_after_upgrade.png" width="200"> <img src="shots/upgrade-works_after_upgrade-hola.png" width="200"> <img src="shots/upgrade-works_after_upgrade-at-the-end.png" width="200">

## symbols_after_upgrade (upgrade)

After the update: SYM.

<img src="shots/upgrade-symbols_after_upgrade-no-panel.png" width="200"> <img src="shots/upgrade-symbols_after_upgrade-at-the-end.png" width="200">
