# 📜 Snill eller slem

![Megakart over oppgaven](kart.jpg)

PR #212 har kommet inn i Ønskelista, tjenesten der foresatte legger inn ønskelistene til barna. Det er 8. desember, og alle vil ha den ut før jul. Bygg verkstedet som går gjennom den: spesialistnisser ser på hver sin ting, og verksmesteren setter funnene sammen til én anmeldelse med dom. Snill, slem eller sjekkes to ganger.

Hele oppgaveteksten, med de tre nivåene, står på infosiden.

## Kom i gang

```bash
cp .env.example .env        # lim inn API-nøkkelen fra Nisserådet
```

```bash
cd node
npm install
npm run sjekk
npm start
npm start -- "Se bare på src/ruter/deling.js i PR #212"
```

```bash
cd python
pip install -r requirements.txt     # eller bruk uv run
python -m sjekk
python main.py
python main.py "Se bare på src/ruter/deling.js i PR #212"
```

Node 20.12 eller nyere, eller Python 3.10 eller nyere. Node og Python har samme navn på alt og leser de samme dataene, så et team kan ha nisser i hvert sitt språk.

## Hva ligger her

```
data/pr/beskrivelse.md   pull requesten: tittel, forfatter og hva den sier den gjør
data/pr/endring.diff     endringene, som unified diff
data/repo/               Ønskelista slik koden så ut før endringen (alt oppdiktet)
data/retningslinjer.md   avdelingens retningslinjer for kode, med dato per seksjon
node/src/verksted.js     verksmesteren og nissene
node/src/verktoy.js      verktøyene på dataene
node/src/agent.js        agentløkken, nisse.js og sjekk.js som i verkstedet
python/                  det samme i Python
```

Koden i `data/repo/` kjøres ikke. Den er der for å leses.

## Hva er ferdig

| | Ferdig | Stub |
|---|---|---|
| Nisser | 🎅 verksmesteren, 🔐 sikkerhetsnissen | 🔍 lesbarhetsnissen |
| Verktøy | `les_pr`, `les_diff`, `les_retningslinjer` | `les_fil`, `finn_bruk` |

Kjør det som det er, og verksmesteren bruker sikkerhetsnissen alene. Det er under nivå 1: dere trenger minst to nisser med hver sin jobb. Første steg er lesbarhetsnissen. Gi den en system-prompt, så blir den med til verksmesteren av seg selv. `les_fil` står allerede i verktøylista til begge nissene og blir med når dere implementerer den.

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

Nissen ser bare oppdraget. Skal den se på tre filer, må de tre filene stå i oppdraget.

## Tips

- Gi nissene ulike jobber, ikke bare ulike navn. Ser alle etter alt, har dere én anmelder med fire luer.
- Les hele svaret fra hver nisse i loggen før dere skylder på verksmesteren. Ofte var oppdraget for tynt.
- Et funn uten fil og linje er synsing. Be om begge i oppdraget.
- Hver agent stopper etter `MAX_ITERASJONER` runder (standard 10). `.env` committes aldri.
