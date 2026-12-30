# v6-preview cbd0cd42: 44 pass, 1 fail, 0 error, 0 crashes

Android 14, es-ES, 601 s

| | Test | Suite | s | Problems |
|---|---|---|---|---|
| pass | fresh_install_defaults | features | 33.4 |  |
| pass | predictions_ready | features | 7.7 |  |
| pass | enable_english_in_settings | features | 10.3 |  |
| pass | left_keys | features | 23.2 |  |
| pass | backspace_only_deletes | features | 61.6 |  |
| pass | forward_delete | features | 6.4 |  |
| pass | done_key | features | 11.9 |  |
| pass | customize_left_keys | features | 19.3 |  |
| pass | modes_cycle | features | 18.7 |  |
| pass | language_long_press | features | 10.8 |  |
| pass | language_hold_like_a_finger | features | 35.6 |  |
| pass | two_languages | features | 121.2 |  |
| pass | language_persists | features | 11.0 |  |
| pass | language_in_other_modes | features | 11.9 |  |
| pass | language_tap_then_hold | features | 7.3 |  |
| pass | language_with_app_hint | features | 6.2 |  |
| pass | language_swipe_on_space (v6) | features | 6.8 |  |
| pass | symbol_panel_t9 (v6) | features | 24.8 |  |
| pass | symbol_panel_abc (v6) | features | 7.4 |  |
| pass | symbol_panel_123 (v6) | features | 7.5 |  |
| pass | emoji_key_opens_smileys (v6) | features | 3.4 |  |
| pass | qwerty_typing | features | 56.0 |  |
| fail | qwerty_switching | features | 43.0 | English is not suggested: ['en', 'entonces', 'encontré', 'envía', 'enciende'] |
| pass | predictions_survive_a_kill | features | 19.5 |  |
| pass | fresh_install_defaults | typing | 32.0 |  |
| pass | predictions_ready | typing | 8.1 |  |
| pass | enable_english_in_settings | typing | 10.9 |  |
| pass | keyboard_layout | typing | 3.5 |  |
| pass | type_spanish | typing | 25.7 |  |
| pass | next_word_hasta_los | typing | 5.5 |  |
| pass | next_word_he | typing | 5.8 |  |
| pass | next_word_probes_es | typing | 77.8 |  |
| pass | tap_next_word | typing | 5.9 |  |
| pass | typo_tolerance | typing | 9.7 |  |
| pass | fast_typing_80ms | typing | 11.1 |  |
| pass | fast_typing_150ms | typing | 12.9 |  |
| pass | typing_soak | typing | 73.9 |  |
| pass | record_video | typing | 22.0 |  |
| pass | first_switch_to_english | typing | 10.0 |  |
| pass | type_english | typing | 19.8 |  |
| pass | next_word_probes_en | typing | 50.1 |  |
| pass | old_release_in_use | upgrade | 91.3 |  |
| pass | install_over_old_release | upgrade | 5.0 |  |
| pass | works_after_upgrade | upgrade | 28.3 |  |
| pass | symbols_after_upgrade (v6) | upgrade | 7.3 |  |

## next_word_probes_es: 17 of 17 contexts show one of the expected words

| Context | Proposals | Expected ones found |
|---|---|---|
| estoy hasta los | huevos · cien · huesos · and · dientes · the | huevos |
| he | estado · is · visto · ido · hecho · comido | comido, ido, hecho, estado, visto |
| buenos | días · amigos · is · aires · was · doesn't | días |
| buenas | noches · tardes · notas · noticias · ideas | noches, tardes |
| muchas | gracias · felicidades · personas · cosas | gracias |
| por | qué · favor · eso · fin · supuesto · cierto | favor |
| te | llamo · gusta · lo · he · gustaría · quiero | quiero, llamo |
| nos vemos | en · el · esta · luego · a · mañana · allí | mañana, luego, allí, el, esta |
| hasta | el · ahora · los · luego · mañana · donde | luego, mañana, ahora |
| me da igual | lo · si · que · a · de · el · con · adónde | que, lo |
| feliz | navidad · cumpleaños · año · día · viaje | cumpleaños, año, navidad |
| cómo estás | ahora · hoy · estos · en · de · me · puedes | hoy |
| qué tal | el · tu · estás · si · te · la · todo · has | estás, todo, el, te |
| voy a ir | a · al · allí · si · mañana · de · en · con | a, al |
| tengo | que · un · una · ganas · la · el · mucho | que, ganas |
| no me lo | creo · dijo · esperaba · puedo · que · dijiste | puedo, creo, esperaba |
| ya he llegado | a · ya · tarde · al · bien · en · un · esta | a, al |

## next_word_probes_en: 11 of 11 contexts show one of the expected words

| Context | Proposals | Expected ones found |
|---|---|---|
| how are | you · things · your · the · we · de · not · very | you |
| thank | you · de · him · me · la · que · for · el | you |
| see you | on · at · in · tomorrow · next · tonight | tomorrow, at |
| good | morning · night · to · luck · afternoon · for | morning, night, luck |
| i love you | too · more · and · so · forever · in · for | so, too |
| let me know | when · if · what · how · the · tomorrow | if, when, what |
| i have to | go · do · get · work · tell · study · buy · take | go, do |
| on my way | home · to · back · in · too · of · out · I | to, home |
| what are you | doing · going · thinking · talking · having | doing |
| i don't know | what · how · if · why · where · who · whether | what, if, how |
| do you want | to · me · anything · a · some · it · us | to |

## fresh_install_defaults (features)

Fresh install, nothing configured: which languages are there and does the mode key switch them?

<img src="shots/features-fresh_install_defaults-first-open.png" width="200"> <img src="shots/features-fresh_install_defaults-after-hold.png" width="200">

## predictions_ready (features)

How long after the dictionary has loaded the next word starts to be proposed.

<img src="shots/features-predictions_ready.png" width="200">

## enable_english_in_settings (features)

Settings > Languages: turn English on, like the user did.

<img src="shots/features-enable_english_in_settings-list.png" width="200"> <img src="shots/features-enable_english_in_settings-english-on.png" width="200">

## left_keys (features)

Tap and hold of the 4 keys on the left (the defaults: SYM, ? …, ¿ ?, ¡ !).

<img src="shots/features-left_keys.png" width="200">

## backspace_only_deletes (features)

Backspace takes the last letter away and leaves the rest of the word as it was.

<img src="shots/features-backspace_only_deletes.png" width="200">

## forward_delete (features)

The "Supr" key deletes what is after the cursor, one by one or while held.

<img src="shots/features-forward_delete.png" width="200">

## done_key (features)

"Hecho" leaves the text as it is and closes the keyboard; holding it starts a new line.

<img src="shots/features-done_key-before.png" width="200"> <img src="shots/features-done_key-hidden.png" width="200">

## customize_left_keys (features)

Hold SYM, choose what button 2 types (a tap and a hold, one of them a phrase), use it and restore it.

<img src="shots/features-customize_left_keys-screen.png" width="200"> <img src="shots/features-customize_left_keys-dialog.png" width="200"> <img src="shots/features-customize_left_keys-saved.png" width="200"> <img src="shots/features-customize_left_keys-keyboard.png" width="200">

## modes_cycle (features)

The mode key goes T9 -> Abc -> 123 -> T9 and each mode types.

<img src="shots/features-modes_cycle-ABC.png" width="200"> <img src="shots/features-modes_cycle-123.png" width="200"> <img src="shots/features-modes_cycle-T9.png" width="200">

## language_long_press (features)

Holding the mode key switches ES -> EN and back; the space bar shows it.

<img src="shots/features-language_long_press-hold-1.png" width="200"> <img src="shots/features-language_long_press-hold-2.png" width="200"> <img src="shots/features-language_long_press-hold-3.png" width="200">

## two_languages (features)

English words with Spanish selected, and the other way around, without switching.

<img src="shots/features-two_languages-english.png" width="200"> <img src="shots/features-two_languages-spanish.png" width="200"> <img src="shots/features-two_languages-both.png" width="200"> <img src="shots/features-two_languages-spanish-in-english.png" width="200">

## language_persists (features)

English stays after hiding the keyboard, in the second field and in a new screen.

<img src="shots/features-language_persists.png" width="200">

## language_in_other_modes (features)

Holding the mode key also works in ABC, and does nothing odd in 123.

<img src="shots/features-language_in_other_modes-ABC.png" width="200"> <img src="shots/features-language_in_other_modes-123.png" width="200">

## language_tap_then_hold (features)

Someone touches the globe (a tap: the mode changes) and then holds it: does the language change?

<img src="shots/features-language_tap_then_hold.png" width="200">

## language_swipe_on_space (features)

Swiping on the space bar changes the language, without writing anything.

<img src="shots/features-language_swipe_on_space-right.png" width="200"> <img src="shots/features-language_swipe_on_space-left.png" width="200">

## symbol_panel_t9 (features)

SYM in T9 mode: write symbols, delete, go through the tabs, come back.

<img src="shots/features-symbol_panel_t9-open.png" width="200"> <img src="shots/features-symbol_panel_t9-tab-recent.png" width="200"> <img src="shots/features-symbol_panel_t9-tab-symbols.png" width="200"> <img src="shots/features-symbol_panel_t9-tab-smileys.png" width="200"> <img src="shots/features-symbol_panel_t9-tab-nature.png" width="200"> <img src="shots/features-symbol_panel_t9-tab-objects.png" width="200"> <img src="shots/features-symbol_panel_t9-tab-travel.png" width="200"> <img src="shots/features-symbol_panel_t9-tab-shapes.png" width="200"> <img src="shots/features-symbol_panel_t9-back.png" width="200">

## symbol_panel_abc (features)

SYM in ABC mode.

<img src="shots/features-symbol_panel_abc-open.png" width="200">

## symbol_panel_123 (features)

SYM in 123 mode.

<img src="shots/features-symbol_panel_123-open.png" width="200">

## emoji_key_opens_smileys (features)

The smiley of the toolbar opens the smileys tab of the panel.

<img src="shots/features-emoji_key_opens_smileys.png" width="200">

## qwerty_typing (features)

Landscape: all letters, typed exactly as pressed, with suggestions, accents and predictions.

<img src="shots/features-qwerty_typing-empty.png" width="200"> <img src="shots/features-qwerty_typing-word.png" width="200"> <img src="shots/features-qwerty_typing-next.png" width="200">

## qwerty_switching (features)

From QWERTY to the numbers, the symbols and English; and T9 comes back in portrait.

<img src="shots/features-qwerty_switching-numbers.png" width="200"> <img src="shots/features-qwerty_switching-symbols.png" width="200"> <img src="shots/features-qwerty_switching-two-languages.png" width="200"> <img src="shots/features-qwerty_switching-english.png" width="200"> <img src="shots/features-qwerty_switching-portrait.png" width="200"> <img src="shots/features-qwerty_switching-at-the-end.png" width="200">

## predictions_survive_a_kill (features)

Android kills the keyboard right after it has learned its n-grams: are they still there afterwards?

<img src="shots/features-predictions_survive_a_kill.png" width="200">

## fresh_install_defaults (typing)

Fresh install, nothing configured: which languages are there and does the mode key switch them?

<img src="shots/typing-fresh_install_defaults-first-open.png" width="200"> <img src="shots/typing-fresh_install_defaults-after-hold.png" width="200">

## predictions_ready (typing)

How long after the dictionary has loaded the next word starts to be proposed.

<img src="shots/typing-predictions_ready.png" width="200">

## enable_english_in_settings (typing)

Settings > Languages: turn English on, like the user did.

<img src="shots/typing-enable_english_in_settings-list.png" width="200"> <img src="shots/typing-enable_english_in_settings-english-on.png" width="200">

## keyboard_layout (typing)

The keyboard renders with the toolbar, the 4 left keys and the right column.

<img src="shots/typing-keyboard_layout.png" width="200">

## type_spanish (typing)

hola / que tal / casa by digits, plus the proposals after the space.

<img src="shots/typing-type_spanish-hola.png" width="200"> <img src="shots/typing-type_spanish-que-tal.png" width="200"> <img src="shots/typing-type_spanish-casa.png" width="200">

## next_word_hasta_los (typing)

"estoy hasta los " proposes "huevos".

<img src="shots/typing-next_word_hasta_los.png" width="200">

## next_word_he (typing)

"he " proposes participles (comido, ido, hecho...).

<img src="shots/typing-next_word_he.png" width="200">

## next_word_probes_es (typing)

Proposals after everyday Spanish contexts.

<img src="shots/typing-next_word_probes_es-estoy-hasta-los.png" width="200"> <img src="shots/typing-next_word_probes_es-he.png" width="200"> <img src="shots/typing-next_word_probes_es-buenos.png" width="200">

## tap_next_word (typing)

Tapping a proposed next word writes it, and the chain goes on.

<img src="shots/typing-tap_next_word.png" width="200">

## typo_tolerance (typing)

"como" with one neighbouring key pressed by mistake (2566 instead of 2666).

<img src="shots/typing-typo_tolerance.png" width="200">

## fast_typing_80ms (typing)

A sentence with a tap every 80 ms: no key may get lost. Measures the time from finger-up to text.

<img src="shots/typing-fast_typing_80ms.png" width="200">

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

<img src="shots/typing-next_word_probes_en-how-are.png" width="200"> <img src="shots/typing-next_word_probes_en-thank.png" width="200"> <img src="shots/typing-next_word_probes_en-see-you.png" width="200">

## old_release_in_use (upgrade)

The current public release, installed and used for a while: English on, some text.

<img src="shots/upgrade-old_release_in_use-list.png" width="200"> <img src="shots/upgrade-old_release_in_use-english-on.png" width="200"> <img src="shots/upgrade-old_release_in_use-in-use.png" width="200">

## works_after_upgrade (upgrade)

After the update: typing, next word, languages.

<img src="shots/upgrade-works_after_upgrade.png" width="200"> <img src="shots/upgrade-works_after_upgrade-hola.png" width="200">

## symbols_after_upgrade (upgrade)

After the update: SYM.

<img src="shots/upgrade-symbols_after_upgrade-open.png" width="200">
