# Retningslinjer for kode i Ønskelisten

Eier: fagrådet i verkstedet. Seksjonene oppdateres hver for seg og har hver sin dato. Sier to seksjoner ulikt, gjelder den med nyest dato.

Retningslinjene gjelder koden som endres eller legges til i en pull request. Eldre kode ryddes når noen likevel er innom den.

## 1. Sikkerhet (oppdatert 2025-03-04)

- SQL bygges aldri ved å lime verdier fra klienten inn i SQL-teksten. Verdier sendes som parametere (`?`) til `hentAlle`, `hentEn` og `utfor`.
- Det som ikke kan være parameter, som kolonnenavn og sorteringsrekkefølge, slås opp i en fast liste i koden. Klienten velger en nøkkel, aldri selve SQL-teksten.
- Hemmeligheter (API-nøkler, passord, signeringsnøkler) ligger aldri i koden. De leses fra miljøet i `src/konfig.js`. Oppdiktede verdier som bare brukes i testene, er ikke hemmeligheter.
- Lenker og tokens som gir tilgang uten innlogging, lages med `crypto.randomBytes`, minst 16 byte. `Math.random` er ikke godt nok.
- Hver rute som bruker en ønskeliste, sjekker at innlogget bruker eier listen (`sjekkEier` i `src/tilgang.js`). Verksmestere kan se alle lister.

## 2. Personvern (oppdatert 2025-05-12)

- Ønskelistene handler om barn. Navn, fødselsdato og adresse logges aldri.
- Personopplysninger om barn sendes bare til tredjeparter vi har avtale med, og bare det de trenger for å gjøre jobben sin.
- Lenker som gir tilgang uten innlogging, skal gå ut.

## 3. Navngiving og lesbarhet (oppdatert 2024-09-10)

- Identifikatorer er på norsk, uten æ, ø og å (`onsker`, `utfor`, `rekkefolge`).
- Funksjoner heter det de gjør, med verb. Korte navn som `d`, `x` og `tmp` bare i løkker på et par linjer.
- Tall med betydning får en navngitt konstant (`TRETTI_DAGER_MS`, ikke `2592000000`).
- Kommentarer forklarer hvorfor, ikke hva. En kommentar som ikke stemmer med koden, er verre enn ingen kommentar.

## 4. Ruter og API (oppdatert 2024-02-05)

- Ruter ligger i `src/ruter/`, én fil per ressurs, og monteres i `src/app.js`.
- Svarene er JSON. Ny ressurs får `201` og `{ id }`.
- Feil i en rute fanges med try/catch og sendes til klienten med status 500 og `{ feil: e.message }`, så frontend kan vise hva som gikk galt.

## 5. Feilhåndtering (oppdatert 2025-10-20)

- Interne feilmeldinger og stakkspor sendes aldri til klienten. De kan avsløre tabellnavn, spørringer og filstier.
- Feil sendes videre med `next(e)`. Den felles feilhåndtereren i `src/app.js` logger dem og svarer `{ feil: 'Noe gikk galt i verkstedet' }` med status 500.
- Forventede feil (ugyldig input, ingen tilgang, finnes ikke) lages med `lagFeil(status, melding)` og får 400, 403 eller 404 med en melding skrevet for brukeren.

## 6. Tester (oppdatert 2025-01-15)

- Hver ny rute har minst én test for det som skal virke, og én for en feil (ugyldig input eller manglende tilgang).
- Testene ligger i `test/` og kjøres med `npm test` (`node:test`).

## 7. Avhengigheter (oppdatert 2025-06-02)

- Nye avhengigheter begrunnes i PR-beskrivelsen.
- Lisensen må være MIT, Apache-2.0, BSD-2-Clause eller BSD-3-Clause. Den som legger til pakken, sjekker lisensen.
- Versjoner låses med `^` eller eksakt, aldri `*` eller `latest`.

## 8. Stil (oppdatert 2024-09-10)

- Formatering styres av Prettier (`npm run format`) og diskuteres ikke i kodegjennomgang.
- `for ... of` eller `.map`, pilfunksjon eller `function`, rekkefølgen på importene: velg det som leses best. Slikt er smak og ikke brudd på retningslinjene. Skriv det gjerne som et forslag, men aldri som noe som må fikses.

## 9. Oppbevaring (oppdatert 2026-11-18)

- Vi beholder ønskelistene fra de to siste årene, i år og i fjor. Eldre lister slettes, med ønskene på dem.
- Et barn som ikke har noen ønskeliste igjen etter det, slettes, med navn, fødselsdato og adresse.
- Slettingen skjer i én transaksjon og logges uten personopplysninger, bare med antall.
