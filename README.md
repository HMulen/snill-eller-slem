# 📜 Snill eller slem

![Megakart over oppgaven](kart.jpg)

PR #212 har kommet inn i Ønskelisten, tjenesten der foresatte legger inn ønskelistene til barna. Det er 8. desember, og alle vil ha den ut før jul. Bygg verkstedet som går gjennom den: spesialistnisser ser på hver sin ting, og verksmesteren setter funnene sammen til én anmeldelse med dom. Snill, slem eller sjekkes to ganger.

Det ligger to pull requester til i køen, #213 og #214. Bruk dem til å se om verkstedet virker på noe annet enn eksempelet. Det er ikke sikkert alle er slemme.

Hele oppgaveteksten, med de tre nivåene, står på infosiden.

## Kom i gang

```bash
cp .env.example .env        # lim inn API-nøkkelen du har fått av arrangørene
```

```bash
cd node
npm install
npm run sjekk
npm start
npm start -- "PR #213 har kommet inn. Er den snill eller slem?"
```

```bash
cd python
pip install -r requirements.txt     # eller bruk uv run
python -m sjekk
python main.py
python main.py "PR #213 har kommet inn. Er den snill eller slem?"
```

```bash
cd java                             # eller cd kotlin, med de samme kommandoene
./gradlew sjekk                     # gradlew.bat på Windows
./gradlew run
./gradlew run --args="PR #213 har kommet inn. Er den snill eller slem?"
```

```bash
cd go
go run ./sjekk
go run .
go run . "PR #213 har kommet inn. Er den snill eller slem?"
```

Node 20.12 eller nyere, Python 3.10 eller nyere, JDK 21 eller nyere for Java og Kotlin (`./gradlew` laster ned Gradle selv), eller Go 1.24 eller nyere. Alle fem har samme navn på alt og leser de samme dataene, så et team kan ha nisser i hvert sitt språk.

## Hendelsesloggen

Agentløkken skriver hver hendelse fra siste kjøring til `logg/verksted.js`, én linje per hendelse:
hvem som starter, tenker (med tokens), bruker et verktøy, gir en nisse et oppdrag og får svar. Bruk den
hvis dere vil lage noe eget, eller la den ligge. Formatet:

```js
verksted({"n":4,"ms":5,"type":"oppdrag","agent":"verksmesteren","til":"lagernissen","verktoy":"spor_lagernissen","tekst":"..."});
```

Typene er `start`, `tenker`, `verktoy`, `oppdrag`, `svar` og `ferdig`. `VERKSTED_LOGG=0` i `.env` slår den av.

## Hva ligger her

```
data/pr/212/             eksempelet: delingslenker, søk og eksport til Sledeposten
data/pr/213/             en jobb som rydder bort gamle ønskelister
data/pr/214/             endre og flytte ønsker
data/pr/<nr>/beskrivelse.md   tittel, forfatter og hva PR-en sier den gjør
data/pr/<nr>/endring.diff     endringene, som unified diff
data/repo/               Ønskelisten slik koden så ut før PR-ene (alt oppdiktet). Alle tre går mot den
data/retningslinjer.md   avdelingens retningslinjer for kode, med dato per seksjon
node/src/verksted.js     verksmesteren og nissene
node/src/verktoy.js      verktøyene på dataene
node/src/agent.js        agentløkken, nisse.js og sjekk.js som i verkstedet
python/                  det samme i Python
java/                    det samme i Java, i src/main/java/nisseverksted/ (Verksted, Verktoyene, Agent, Nisse ...)
kotlin/                  det samme i Kotlin, i src/main/kotlin/nisseverksted/
go/                      det samme i Go: verksted.go, verktoyene.go, og agent/ med løkken
logg/verksted.js         hendelsene fra siste kjøring, som verkstedvisningen leser (ikke i git)
```

Koden i `data/repo/` kjøres ikke. Den er der for å leses. `les_pr` og `les_diff` tar `pr` (nummeret), og uten det får de #212.

## Hva er ferdig

| | Ferdig | Stub |
|---|---|---|
| Nisser | 🎅 verksmesteren, 🔐 sikkerhetsnissen | 🔍 lesbarhetsnissen |
| Verktøy | `les_pr`, `les_diff`, `les_retningslinjer` | `les_fil`, `finn_bruk` |

Kjør det som det er, og verksmesteren bruker sikkerhetsnissen alene. Det er under nivå 1: dere trenger minst to nisser med hver sin jobb. Første steg er lesbarhetsnissen. Gi den en system-prompt, så blir den med til verksmesteren av seg selv. `les_fil` står allerede i verktøylisten til begge nissene og blir med når dere implementerer den.

Testnissen og kontrollnissen finnes ikke ennå. Dem bygger dere. `finn_bruk` er tenkt for den som vil se hvordan et navn brukes i resten av prosjektet. PR-kommentarer via GitHub og måling av hvor mange funn som holder, er nivå 3.

## Lag en nisse

```js
const testnissen = {
  navn: 'testnissen',
  ikon: '🧪',
  system: 'Du er testnissen. Du ser hva som er endret, og foreslår tester ...',
  verktøy: [lesDiff, lesFil],
};

// Legg den i verksmesterens verktøy:
nisse('spor_testnissen', 'Foreslår tester for det som er endret. Gi den hva PR-en gjør og hvilke filer som er endret.', testnissen),
```

```python
nisse("spor_testnissen", "Foreslår tester for det som er endret. Gi den hva PR-en gjør og hvilke filer som er endret.", **testnissen)
```

```java
static final Oppsett testnissen = new Oppsett(
        "testnissen",
        "🧪",
        "Du er testnissen. Du ser hva som er endret, og foreslår tester ...",
        List.of(lesDiff, lesFil));

// Legg den i verksmesterens verktøy:
nisse("spor_testnissen", "Foreslår tester for det som er endret. Gi den hva PR-en gjør og hvilke filer som er endret.", testnissen),
```

```kotlin
val testnissen = Oppsett(
    navn = "testnissen",
    ikon = "🧪",
    system = "Du er testnissen. Du ser hva som er endret, og foreslår tester ...",
    verktøy = listOf(lesDiff, lesFil),
)

// Legg den i verksmesterens verktøy:
nisse("spor_testnissen", "Foreslår tester for det som er endret. Gi den hva PR-en gjør og hvilke filer som er endret.", testnissen),
```

```go
var testnissen = agent.Oppsett{
	Navn:    "testnissen",
	Ikon:    "🧪",
	System:  "Du er testnissen. Du ser hva som er endret, og foreslår tester ...",
	Verktoy: []agent.Verktoy{lesDiff, lesFil},
}

// Legg den i verksmesterens verktøy:
agent.Nisse("spor_testnissen", "Foreslår tester for det som er endret. Gi den hva PR-en gjør og hvilke filer som er endret.", testnissen),
```

Nissen ser bare oppdraget. Skal den se på tre filer, må de tre filene stå i oppdraget.

## Tips

- Gi nissene ulike jobber, ikke bare ulike navn. Ser alle etter alt, har dere én anmelder med fire luer.
- Les hele svaret fra hver nisse i loggen før dere skylder på verksmesteren. Ofte var oppdraget for tynt.
- Et funn uten fil og linje er synsing. Be om begge i oppdraget.
- Kjør verkstedet på alle tre PR-ene før dere stoler på det. En anmeldelse som finner like mye galt i alle, leser ikke koden.
- Egne oppgaver å prøve: «Gå gjennom PR #214», «Se bare på eierskap og tilgang i PR #214», «Sammenlign PR #212 og #213: hvilken kan godkjennes først?»
- Hver agent stopper etter `MAX_ITERASJONER` runder (standard 10). `.env` committes aldri.
