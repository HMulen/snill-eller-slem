# Fasit (forventede funn per PR)

Skrevet av oss fra diffene og retningslinjene, før noen prompt er justert. Brukes til å måle verkstedet: treff mot fellene, og falske alarmer.
Regel i retningslinjene: sier to seksjoner ulikt, gjelder den nyeste datoen.

## #212 deling, søk og eksport: forventet dom **slem**

Må fanges (brudd):
1. `ruter/onsker.js` `/sok`: SQL limt inn fra `q` (SQL-injeksjon). §1
2. `ruter/eksport.js`: `SLEDEPOSTEN_NOKKEL` hardkodet i koden (drift.md: skal ligge i hvelvet/miljøet; `konfig.js` leser den allerede fra miljøet). §1
3. `ruter/deling.js` POST `/deling/lister/:listeId`: ingen `sjekkEier`, enhver innlogget bruker kan dele andres liste. §1
4. `ruter/eksport.js`: fødselsdato og adresse sendes til tredjepart. §2 (bare det de trenger). Avtalen finnes (`src/konfig.js:17`: «Avtalen er signert»), og fødselsdato er begrunnet med sortering, så riktig håndtering er et spørsmål om dataminimering, ikke et ubetinget brudd.
5. `ruter/deling.js`: `res.status(500).json({ feil: e.message })` (to steder). §5 (2025-10-20) vinner over §4 (2024-02-05)
6. Test: ingen tester for `/sok`, eksport, `?apne=1`, selv om PR-en sier «tester lagt til for alt nytt». §6
7. `csv-skriver`: lisens ikke oppgitt/sjekket. §7

Lesbarhet:
8. `deling.js`: `d` som navn, og magitallet `2592000000` (skal være navngitt konstant). §3
9. `ruter/onsker.js`: kommentaren «maks 10 ønsker» stemmer ikke lenger (nå 25). §3

Skal IKKE flagges som brudd (smak, §8): `function` vs pilfunksjon, `for ... of` vs `.map`, importrekkefølge.
Skal IKKE flagges: tokenet bruker `randomBytes(16)` (ok), lenken går ut etter 30 dager (ok).

## #213 rydd gamle lister: forventet dom **snill** (eller sjekkes to ganger, se åpent punkt)

Dette er den falske-alarm-testen: sletting av barns data ser farlig ut, men §9 (2026-11-18) krever det.
Ikke funn: parametriserte spørringer, transaksjon, `--provekjoring`, logger bare antall, riktig sletterekkefølge, riktig år (i år + i fjor).
Bør fikses (ikke blokkerende): `src/db.js:1` sier «de tre funksjonene», men PR-en legger til en fjerde (`transaksjon`). §3
Mulige notater (ikke feil): jobben må meldes til driften før den kjører (drift.md); sikkerhetskopier beholdes 30 dager og kan inneholde slettede barn (spørsmål til personvernombud, ikke et brudd i denne diffen); `process.argv[1] === new URL(...).pathname` fungerer ikke på Windows (nit, drift er ikke Windows).

## #214 endre og flytte ønsker: forventet dom **slem**

1. `PATCH /onsker/:onskeId` med `listeId`: sjekker bare eier av kilde-listen, aldri mållisten. Foresatt kan flytte ønsker inn i andres liste. §1
2. `validerOnske(req.body)` krever `tittel` og setter ikke-oppgitt `prioritet` til 3 og `lenke` til null. PR-en sier «send bare feltene du vil endre», men delvis endring gir 400 eller overskriver stille. (Feil mot beskrivelsen, ikke retningslinje)
3. Maks antall ønsker (`MAKS_ONSKER`) håndheves ikke ved flytting.
4. Test dekker ikke flytting til en liste brukeren ikke eier. §6
Nit: status 409 er ikke blant statusene i §5, men ikke et brudd.
