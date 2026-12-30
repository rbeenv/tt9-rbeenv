# TT9 Plus

Fork personal de [Traditional T9](https://github.com/sspanak/tt9) (licencia Apache 2.0) con un texto predictivo más parecido al de TouchPal.

## Cambios respecto al original

1. **Corrección de teclas equivocadas** (nuevo, activado por defecto)
   Si pulsas sin querer una tecla vecina del teclado 3x4 (por ejemplo, el 5 en vez del 6), el teclado también busca las palabras que habrías escrito con la tecla correcta. Si una de ellas es mucho más común que lo que has tecleado literalmente, aparece antes.
   - Solo cuenta una tecla equivocada por palabra y solo vecinas en horizontal o vertical (2↔3, 2↔5, 5↔4/6/8...).
   - No toca las secuencias con puntuación (1) ni con espacio (0).
   - Si nada encaja, las letras literales siguen disponibles al final de la lista para escribir palabras nuevas.
   - La búsqueda se corta si sigues tecleando o si pasan 350 ms, así que no ralentiza la escritura.
   - Se puede desactivar en Ajustes → Teclado → Lectura de mente → "Corrección de teclas equivocadas".
   - Código: `db/words/FuzzyKeys.java` (lógica pura) y `WordStore.getFuzzy()` (consultas a la base de datos).

2. **Predicción de la palabra siguiente y autocompletado activados por defecto**
   TT9 ya tenía esta función ("Lectura de mente", con n-gramas de español), pero venía desactivada.

3. **Se instala junto al TT9 original**
   La versión de depuración usa el paquete `io.github.sspanak.tt9.plus`, así que no choca con el TT9 de Play Store.

4. **Teclado en pantalla parecido al de la captura de referencia** (valores por defecto; todo se puede cambiar en Ajustes)
   - Columna derecha: borrar, cambio de modo predictivo/ABC (muestra el modo actual, como la tecla "T9"), mayúsculas e intro.
   - Columna izquierda: añadir palabra, dictado por voz, emojis y ajustes (en la referencia están en la barra superior).
   - Fila inferior con la forma "espacio largo": coma, espacio y punto.
   - Diferencias que quedan: no hay columna de ¡ ¿ @ SYM ni barra de herramientas encima de las teclas.

5. **Versión 2 (tras las pruebas de uso real)**
   - Frecuencias del diccionario español recalculadas con [wordfreq](https://github.com/rspeer/wordfreq) (subtítulos, redes, Wikipedia, noticias). En palabras ambiguas del teclado 3x4, la primera sugerencia acierta el 88,8 % de las veces (antes 83,6 %), ponderado por lo que se usa cada palabra.
   - Pares y tríos de palabras para la palabra siguiente: se añaden 6.071 de Google Books Ngram (vía [orgtre/google-books-ngram-frequency](https://github.com/orgtre/google-books-ngram-frequency)), ordenados para que los más frecuentes ganen.
   - La corrección también tiene en cuenta las teclas en diagonal (con más penalización) y tiene más margen de tiempo.
   - Columna izquierda por defecto: ¡ ¿ @ y añadir palabra (teclas I, Q, A y 2 en "Orden de teclas").

6. **Versión 3**
   - Palabra siguiente: pares y tríos de palabras sacados de los corpus de Universal Dependencies (AnCora y GSD, unas 32.000 frases) más ~240 frases habituales de mensajería. Con mensajes de prueba que no se usan para entrenar, la primera propuesta acierta el 19,7 % (v2: 6,6 %) y entre las 3 primeras el 33,9 % (v2: 14,8 %). Con frases de noticias de prueba (UD PUD), la primera acierta el 12,6 % (v2: 9,0 %) y entre las 3 primeras el 19,2 % (v2: 13,5 %).
   - 62 palabras habituales que faltaban (jaja, finde, peli, porfa, tranqui, diminutivos como gatito o cosita...).
   - El APK solo lleva los diccionarios de español e inglés (`-Ptt9Dictionaries=es,en`) y se compila sin modo depuración, para que vaya más rápido.
   - Firma fija: el workflow usa la clave del secreto `TT9PLUS_KEYSTORE_B64`. Sin ese secreto no se publica la Release, para no repartir un APK que luego no se pueda actualizar.

7. **Versión 4 (disposición TouchPal / TyNi)**
   - Columna izquierda con 4 teclas configurables (W, X, Y, Z en "Orden de teclas"): por defecto SYM, ? (mantener: …), ¿ (mantener: ?), ¡ (mantener: !). Se cambian en Ajustes → Teclado → Orden de teclas Fn → "Teclas con tus propios caracteres", con el formato "pulsar mantener", por ejemplo "¡ !". "SYM" abre la lista de símbolos.
   - Columna derecha: borrar, modo (pulsar: T9 → Abc → 123; mantener: cambiar de idioma), mayúsculas e intro.
   - Barra espaciadora con el idioma (ES / EN) cuando hay más de uno activado; coma y punto a los lados.
   - Barra de herramientas encima de las teclas: añadir palabra, edición/portapapeles, dictado, emojis, ajustes y cambiar de teclado.
   - Tema oscuro "TouchPal" con el intro en turquesa (por defecto; se puede cambiar en Apariencia).
   - Palabra siguiente activada en todos los campos de texto (WhatsApp incluido) y más expresiones coloquiales ("estoy hasta los…", "he comido / ido / trabajado"...).

8. **Versión 5**
   - Arreglo de la palabra siguiente: en modo predictivo, el espacio se quedaba "pendiente" (mostrando la lista de la tecla 0) hasta la siguiente pulsación, y por ese camino TT9 nunca pedía la palabra siguiente. Ahora la barra espaciadora escribe el espacio al momento y las predicciones salen enseguida. Se puede desactivar en Modo predictivo → "El espacio se escribe al momento".

9. **Versión 6**
   - Palabra siguiente: modelo de lenguaje propio (hasta 4 palabras de contexto) entrenado con miles de frases en español y en inglés. Está en `app/languages/ngrams/{es,en}-lm.bin` (menos de 4 MB cada uno) y se genera con `scripts/lm/`. Con mensajes de chat de prueba en español, la palabra correcta está entre las 5 primeras el 40 % de las veces (v5: 5 %). Los mensajes de prueba los escribió la misma fuente que parte del entrenamiento, así que la cifra real puede ser algo menor.
   - Corrección de teclas equivocadas: también tiene en cuenta las palabras anteriores.
   - Idioma: español e inglés activados de serie. Se cambia deslizando la barra espaciadora o manteniendo la tecla T9, y se conserva al cambiar de campo o de aplicación.
   - SYM abre un panel a pantalla de teclado con símbolos y emojis por pestañas (recientes, símbolos, caras, naturaleza, objetos, viajes y formas).
   - Botones de la izquierda: se mantiene pulsado SYM y se abre la pantalla para elegir qué escribe cada uno al tocarlo y al mantenerlo (un signo, una palabra, una frase o un emoji).
   - Ya no se pierden letras al escribir muy rápido ni en la primera palabra.
   - Pruebas automáticas en un Android emulado (`tests/emulator/`, workflow `emulator-tests.yml`) con cada push a una rama `v6-*`.

10. **Versión 7**
   - "Supr" sustituye en la barra a la tecla de cambiar de teclado: borra lo que hay detrás del cursor. Para cambiar de teclado, se desliza hacia arriba o hacia abajo sobre la tecla T9.
   - Borrar hacia atrás solo quita la última letra. La palabra ya no se cambia por otra sugerencia.
   - "Hecho" sustituye a OK: deja el texto como está y cierra el teclado. Manteniéndolo, salta de línea.
   - En horizontal, el teclado pasa a QWERTY (con ñ en español) y en vertical vuelve a T9. Escribe exactamente lo que se pulsa y sugiere palabras más largas o con tilde. Las vocales llevan tilde al mantenerlas. Los números están en "123".

11. **Versión 8**
   - Español e inglés a la vez, sin cambiar de idioma. El teclado detecta el idioma de lo que ya está escrito y sugiere en ese (`LanguageMix`). El idioma elegido solo decide cuál va primero cuando no hay nada escrito. Hace falta tener los dos activados en los ajustes.
   - En horizontal, la barra de iconos de los números tiene la misma altura que las teclas, y "Supr" ya no se corta.

## Resultados (simulación con el diccionario español de TT9)

Palabras comunes con una tecla vecina mal pulsada:

| | 1ª sugerencia | Entre las 3 primeras |
|---|---|---|
| TT9 original | 0 % | 0 % |
| TT9 Plus | 85-86 % | 97-98 % |

Palabras bien escritas que pierden el primer puesto: 0,1-0,3 %. El margen de penalización (`FUZZY_PENALTY = 45`) se eligió probando 30, 45, 60 y 80.

## Cómo conseguir el APK

En GitHub, el workflow `.github/workflows/build-fork.yml` compila el APK en cada push. Para descargarlo: pestaña Actions → la última ejecución → artefacto `TT9-Plus-apk`.

En local: `./gradlew generateDocs buildDefinition buildDictionaryDownloads copyDownloadsToAssets assembleFullDebug`. El APK sale en `app/build/outputs/apk/full/debug/`.
