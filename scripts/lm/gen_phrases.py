#!/usr/bin/env python3
"""Expands handwritten templates into chat-like sentences (seeded, reproducible).
Usage: gen_phrases.py es|en > out.txt
In a template, {name} picks from the slot lists; every slot list only holds options that agree
grammatically with every template that uses it."""
import random, re, sys

ES_SLOTS = dict(
 hora='a la una|a las dos|a las tres|a las cuatro|a las cinco|a las seis|a las siete|a las ocho|a las nueve|a las diez|a las once|a las doce|a las ocho y media|a las nueve y media|a las siete y media|a las cinco y cuarto|a las diez menos cuarto'.split('|'),
 dia='el lunes|el martes|el miércoles|el jueves|el viernes|el sábado|el domingo'.split('|'),
 cuando='mañana|hoy|esta tarde|esta noche|este finde|el viernes|el sábado|el domingo|la semana que viene|luego|más tarde|pasado mañana|mañana por la mañana|mañana por la tarde'.split('|'),
 rato='en un rato|en cinco minutos|en diez minutos|en media hora|en una hora|en un cuarto de hora|en nada'.split('|'),
 lugar='a casa|al cine|al centro|al bar|al parque|a la playa|al gimnasio|al médico|al supermercado|a la piscina|a casa de mis padres|al trabajo|a la farmacia|al banco|a la montaña|al aeropuerto|al campo|al restaurante nuevo'.split('|'),
 sitio='en casa|en el trabajo|en el bar|en el parque|en la playa|en la oficina|en el centro|en casa de mis padres|en el coche|en el tren|en el hospital|en la estación|en el aeropuerto|en clase|en la puerta|en la plaza|en el restaurante'.split('|'),
 quien='mi madre|mi padre|mi hermana|mi hermano|mi abuela|mi prima|mi novio|mi novia|mi marido|mi mujer|mi jefe|mi vecina|un amigo|una amiga|mi compañero de piso'.split('|'),
 tuquien='tu madre|tu padre|tu hermana|tu hermano|tu primo|tu mujer|tu marido|tu novia|tu novio|tu abuela'.split('|'),
 inf='comer|cenar|salir|dormir|trabajar|estudiar|descansar|hablar contigo|ir al cine|ir a la playa|ver la tele|ver el partido|cocinar|limpiar la casa|hacer la compra|hacer deporte|salir a correr|dar una vuelta|tomar algo|tomar un café|jugar al fútbol|leer un rato|llamar a mi madre|ir al médico|recoger a los niños|comprar un regalo'.split('|'),
 cosa='el pan|la leche|las llaves|el cargador|el paraguas|la chaqueta|el móvil|las entradas|el vino|las bebidas|el postre|el dinero|los papeles|el portátil|la tarta|los billetes|el abrigo|las gafas'.split('|'),
 compra='pan|leche|huevos|fruta|cerveza|hielo|agua|tomates|patatas|queso|jamón|arroz|pollo|pescado|café|aceite|papel higiénico|detergente|yogures|cebollas|verdura'.split('|'),
 plato='una tortilla de patatas|una paella|una pizza|una ensalada|pasta|arroz con pollo|lentejas|croquetas|macarrones|sopa|pescado al horno|unas hamburguesas|un cocido|gazpacho|unas tostadas'.split('|'),
 part='comido|cenado|llegado|terminado|salido|dormido|trabajado|estudiado|aparcado|desayunado|acabado|hablado con él|hablado con ella|ido al médico|hecho la compra|hecho la cena|visto el partido|visto tu mensaje|comprado el pan|pagado la cena|limpiado la casa|recogido a los niños|pedido cita|llamado al médico'.split('|'),
 ger='trabajando|comiendo|cenando|estudiando|durmiendo|cocinando|viendo una serie|viendo el partido|esperando el autobús|esperándote|saliendo de casa|llegando a casa|conduciendo|limpiando la casa|haciendo la compra|haciendo la cena|hablando con mi madre|jugando con los niños|leyendo|desayunando|paseando al perro'.split('|'),
 adjm='cansado|contento|nervioso|liado|ocupado|enfadado|preocupado|aburrido|triste|agobiado|orgulloso de ti|emocionado|dormido'.split('|'),
 adjf='cansada|contenta|nerviosa|liada|ocupada|enfadada|preocupada|aburrida|triste|agobiada|orgullosa de ti|emocionada|dormida'.split('|'),
 duele='la cabeza|la espalda|la garganta|la barriga|el estómago|la rodilla|el brazo|el cuello|una muela|la pierna'.split('|'),
 cumple='de mi madre|de mi padre|de mi hermana|de mi sobrino|de Marta|de Carlos|de mi hijo|de mi hija|de la abuela|de mi mejor amiga'.split('|'),
 equipo='el Madrid|el Barça|el Atleti|el Betis|el Sevilla|la selección|el Valencia|el Athletic'.split('|'),
 num='dos|tres|cuatro|cinco|seis|siete|ocho|diez|quince|veinte'.split('|'),
 huevos='de trabajar|de esperar|de este tema|de tanto lío|de madrugar|del trabajo|del jefe|de los vecinos|de estudiar|del tráfico|del calor|de la lluvia|de ti|de todo|de esto|ya'.split('|'),
)
ES = '''quedamos {cuando} {hora}?
quedamos {dia} para {inf}?
nos vemos {cuando} {hora}
nos vemos {dia} {hora}
nos vemos {sitio} {hora}
nos vemos {rato} {sitio}
vamos {lugar} {cuando}?
te apetece ir {lugar} {cuando}?
te apetece {inf} {cuando}?
me apetece mucho {inf}
no me apetece nada {inf}
voy {lugar}, quieres algo?
voy {lugar} {rato}
voy a {inf}
voy a {inf} {rato}
voy a {inf} y luego te llamo
me voy {lugar}
me voy {lugar} {rato}
me voy a {inf}
al final me voy {lugar} con {quien}
vamos a {inf} {cuando}
vas a {inf} {cuando}?
vais a {inf} {cuando}?
quiero {inf}
quiero {inf} {cuando}
quiero ir {lugar}
no quiero {inf}
quieres {inf} {cuando}?
quieres que vayamos {lugar}?
puedes traer {cosa}?
puedes comprar {compra}?
puedes comprar {compra} y {compra}?
puedes venir {cuando}?
puedes venir {hora}?
puedes llamar a {tuquien}?
no puedo {inf} {cuando}
tengo que {inf}
tengo que {inf} {cuando}
tengo que ir {lugar}
tengo que ir {lugar} {cuando}
tenemos que {inf} {cuando}
tengo ganas de {inf}
no tengo ganas de {inf}
hay que comprar {compra}
hay que comprar {compra} y {compra}
compra {compra} cuando vengas
trae {cosa} cuando vengas
no queda {compra} en casa
no te olvides de {cosa}
no te olvides de {inf}
no encuentro {cosa}
has visto {cosa}?
me he dejado {cosa} {sitio}
se me ha olvidado {cosa}
se me ha olvidado comprar {compra}
estoy {sitio}
estoy {sitio} con {quien}
estoy {ger}
estoy {ger}, luego te llamo
estoy {ger}, ahora no puedo hablar
estaba {ger} y no he visto el mensaje
estoy muy {adjm}
estoy muy {adjf}
estoy un poco {adjm}
estoy un poco {adjf}
estás {adjm}?
estás {adjf}?
hoy estoy muy {adjm}
hoy estoy muy {adjf}
he {part}
he {part} ya
he {part} {sitio}
ya he {part}
todavía no he {part}
aún no he {part}
has {part}?
has {part} ya?
ha {part} ya {tuquien}?
hemos {part}
hemos {part} ya
habéis {part}?
habéis {part} ya?
han {part} ya?
me duele {duele}
me duele mucho {duele}
me duele {duele} desde ayer
{quien} está {sitio}
{quien} me ha dicho que sí
{quien} me ha dicho que no puede venir
{quien} viene {cuando}
{quien} dice que vengas {cuando}
{quien} ha {part}
he quedado con {quien} {hora}
he quedado con {quien} para {inf}
he quedado {dia} con {quien}
hoy hay {plato} para comer
he hecho {plato}
voy a hacer {plato}
me apetece {plato}
esta noche ceno {plato}
{dia} es el cumple {cumple}
{dia} es el cumpleaños {cumple}
mañana es el cumple {cumple}
{dia} trabajo hasta las {num}
salgo de trabajar {hora}
salgo {hora}
llego {rato}
llego {hora}
llego sobre las {num}
te llamo {rato}
te llamo {cuando}
te llamo {hora}
te recojo {hora}
te recojo {sitio}
te espero {sitio}
te espero {sitio} {hora}
te veo {cuando}
te veo {rato}
luego te llamo y me cuentas
{cuando} te digo algo
{cuando} no puedo, tengo que {inf}
{cuando} no puedo, y {dia}?
{cuando} voy {lugar}
{cuando} vamos {lugar} con {quien}
hoy juega {equipo} {hora}
has visto lo de {equipo}?
qué partidazo de {equipo}
ha ganado {equipo}
ha perdido {equipo}
esta noche juega {equipo}
dónde vemos el partido {cuando}?
estoy hasta los huevos {huevos}
está hasta los huevos {huevos}
estamos hasta los huevos {huevos}
estoy hasta las narices {huevos}
qué tal {tuquien}?
cómo está {tuquien}?
dale un beso a {tuquien}
saluda a {tuquien} de mi parte
dile a {tuquien} que me llame
dile a {tuquien} que estoy {sitio}
he hablado con {tuquien}
he visto a {tuquien} {sitio}
cuándo vas a {inf}?
a qué hora vas {lugar}?
a qué hora sale {tuquien}?
la reunión es {dia} {hora}
la cena es {dia} {hora}
la cita es {dia} {hora}
tengo cita {dia} {hora}
tengo médico {dia} {hora}
tengo examen {dia}
tengo turno de noche {dia}
hemos reservado mesa {hora}
hemos reservado para {dia} {hora}
son {num} euros
me debes {num} euros
te debo {num} euros
quedan {num} días para las vacaciones
faltan {num} minutos
somos {num} para cenar
acabo de {inf}
antes de {inf} te llamo
después de {inf} te escribo
gracias por {cosa}
gracias por venir {cuando}
muchas gracias por {cosa}
si quieres vamos {lugar} {cuando}
si quieres quedamos {cuando} para {inf}
si vas {lugar} avísame
cuando salga del trabajo voy {lugar}
cuando termine de {inf} te aviso
mejor quedamos {cuando}
mejor vamos {lugar}
me va bien {cuando}
me viene bien {cuando}
te viene bien {cuando} {hora}?
{cuando} te viene bien?
ya estoy {sitio}
ya estamos {sitio}
estamos {sitio}, dónde estás?
estás {sitio}?
estáis {sitio}?
sigo {sitio}
sigo {ger}
llevo una hora {ger}
llevo toda la mañana {ger}'''.split('\n')

EN_SLOTS = dict(
 at='at one|at two|at three|at four|at five|at six|at seven|at eight|at nine|at ten|at half past six|at half past seven|around five|around six|around eight'.split('|'),
 day='on Monday|on Tuesday|on Wednesday|on Thursday|on Friday|on Saturday|on Sunday'.split('|'),
 when='tomorrow|today|tonight|this weekend|this afternoon|this evening|on Friday|on Saturday|on Sunday|next week|later|after work|tomorrow morning|tomorrow night'.split('|'),
 soon='in five minutes|in ten minutes|in a minute|in half an hour|in an hour|in a bit|soon'.split('|'),
 to='to the gym|to the beach|to the cinema|to the shop|to the park|to the pub|to the doctor|to the bank|to the airport|to the supermarket|to my parents\' house|home|to work|to school|to the office|to the restaurant'.split('|'),
 place='at home|at work|at the gym|at the station|at the airport|at the pub|at the office|at the park|at the beach|at the restaurant|at the hospital|at school|at my parents\' house|in the car|on the bus|on the train|in bed|outside|in town'.split('|'),
 who='my mum|my dad|my sister|my brother|my boss|my friend|my wife|my husband|my girlfriend|my boyfriend|my grandma|my cousin|my neighbour|a friend'.split('|'),
 yourwho='your mum|your dad|your sister|your brother|your wife|your husband|your boss|your parents|your girlfriend|your boyfriend'.split('|'),
 inf='eat|sleep|go out|go home|go to bed|go shopping|go for a walk|go for a run|go to the beach|go to the gym|watch the game|watch a movie|have dinner|have lunch|have a coffee|have a drink|cook something|clean the house|stay home|study|work|talk to you|see you|call my mum|buy a present|pick up the kids|play football|take a break|do some shopping'.split('|'),
 thing='the keys|the tickets|my charger|my phone|my wallet|the wine|some food|the money|my umbrella|your jacket|the cake|the documents|my laptop|your book|the car|my glasses'.split('|'),
 buy='milk|bread|eggs|cheese|beer|wine|water|fruit|chicken|rice|coffee|tomatoes|potatoes|toilet paper|pasta|onions|juice|ice|butter|sugar'.split('|'),
 food='pizza|pasta|chicken|soup|a salad|burgers|fish and chips|curry|sushi|sandwiches|tacos|steak|a roast'.split('|'),
 pp='eaten|finished|arrived|left|seen it|seen your message|been there|heard from him|heard from her|spoken to him|decided|started|done it|had lunch|had dinner|told her|paid the bill|bought the tickets|found my keys|slept well|cleaned the kitchen'.split('|'),
 ing='working|cooking dinner|having lunch|having dinner|watching TV|watching the game|driving|studying|waiting for the bus|waiting for you|leaving now|getting ready|making dinner|doing the washing|playing with the kids|walking the dog|reading|having breakfast|getting dressed|talking to my mum'.split('|'),
 adj='tired|happy|busy|hungry|bored|excited|nervous|sick|angry|sad|proud of you|worried|stressed|ready|cold|thirsty|sleepy'.split('|'),
 hurts='head|back|stomach|throat|knee|neck|tooth|leg|foot|arm'.split('|'),
 num='two|three|four|five|six|seven|eight|ten|fifteen|twenty'.split('|'),
)
EN = '''are you free {when}?
are you coming {when}?
are you going {to} {when}?
are you still {place}?
are you {place}?
are you {adj}?
are you {ing}?
do you want to {inf}?
do you want to {inf} {when}?
do you want to go {to} {when}?
do you want {food} for dinner?
do you need anything from the shop?
shall we {inf} {when}?
shall we meet {at}?
shall we go {to}?
let's {inf} {when}
let's meet {when} {at}
let's meet {place} {at}
let's go {to} {when}
let's have {food} tonight
see you {when}
see you {when} {at}
see you {soon}
see you {place}
see you {day} {at}
I'm {ing}
I'm {ing}, I'll call you later
I'm {ing}, can I call you back?
I was {ing}, sorry
I'm {place}
I'm {place} with {who}
I'm still {place}
I'm so {adj}
I'm really {adj}
I'm a bit {adj}
I'm very {adj} today
I'm not {adj}
I'm going {to}
I'm going {to} {when}
I'm going {to}, do you want anything?
I'm going to {inf}
I'm going to {inf} {when}
I'm going to {inf} with {who}
I'm not going to {inf}
I'm about to {inf}
I'm meeting {who} {when}
I'm meeting {who} {at}
I want to {inf}
I want to {inf} {when}
I don't want to {inf}
I need to {inf}
I need to {inf} {when}
I need to go {to}
I need to buy {buy}
I have to {inf}
I have to {inf} {when}
I have to go {to} {when}
I'd love to {inf}
I'd like to {inf} {when}
I can't {inf} {when}
I can {inf} {when}
I'll be there {at}
I'll be there {soon}
I'll be home {at}
I'll be home {soon}
I'll call you {when}
I'll call you {soon}
I'll pick you up {at}
I'll meet you {place} {at}
I'll see you {when}
I'll bring {thing}
I'll buy {buy} on the way home
I'll let you know {when}
I've {pp}
I've already {pp}
I've just {pp}
I haven't {pp} yet
have you {pp}?
have you {pp} yet?
has {yourwho} {pp} yet?
have you seen {thing}?
I can't find {thing}
I forgot {thing}
I left {thing} {place}
don't forget {thing}
don't forget to {inf}
don't forget to buy {buy}
can you bring {thing}?
can you buy {buy}?
can you get {buy} and {buy}?
can you come {when}?
can you call {yourwho}?
can you pick me up {at}?
we need {buy}
we need {buy} and {buy}
we're out of {buy}
we're {place}
we're {ing}
we're going {to} {when}
we're having {food} for dinner
we could {inf} {when}
{who} is {place}
{who} is coming {when}
{who} is {ing}
{who} says hi
{who} said yes
{who} can't come {when}
{who} wants to {inf}
how is {yourwho}?
say hi to {yourwho}
tell {yourwho} I said hi
tell {yourwho} to call me
I spoke to {yourwho} yesterday
I saw {yourwho} {place}
my {hurts} hurts
my {hurts} is killing me
the meeting is {day} {at}
the party is {day} {at}
the game starts {at}
the train leaves {at}
dinner is {at}
dinner is ready {soon}
I finish work {at}
I get home {at}
I have a meeting {at}
I have an appointment {day} {at}
I have an exam {day}
I'm working {day}
I'm off {day}
what time are you going {to}?
when are you going {to}?
when are you going to {inf}?
what are you doing {when}?
thanks for {thing}
it costs {num} pounds
it takes {num} minutes
only {num} days to go
there are {num} of us
{when} works for me
{when} is fine
I can't {when}, how about {day}?
if you want we can {inf} {when}
if you're {place} let me know
let me know if you want to {inf}
let me know if you can come {when}
let me know when you're {place}
let me know when you've {pp}
I hope you're not {adj}
you must be {adj}
you look {adj}'''.split('\n')


def expand(templates, slots, per_template, rnd):
	out = []
	for t in templates:
		seen = set()
		for _ in range(per_template * 3):
			s = re.sub(r'\{(\w+)\}', lambda m: rnd.choice(slots[m.group(1)]), t)
			seen.add(s)
			if len(seen) >= per_template:
				break
		out += sorted(seen)
	return out


if __name__ == '__main__':
	lang = sys.argv[1]
	rnd = random.Random(1234)
	for s in expand(ES if lang == 'es' else EN, ES_SLOTS if lang == 'es' else EN_SLOTS, 25, rnd):
		print(s)
