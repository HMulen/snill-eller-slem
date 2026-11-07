# Ønskelisten

Tjenesten der foresatte legger inn ønskelistene til barna, og der verkstedet ser hva som skal lages og leveres.

- `src/app.js` setter sammen appen, ruterne og den felles feilhåndtereren
- `src/ruter/` én fil per ressurs
- `src/tilgang.js` innlogging, roller og eierskap
- `src/db.js` SQLite og tabellene
- `src/konfig.js` alt som leses fra miljøet
- `src/logg.js` hendelser uten personopplysninger
- `src/frister.js` året og datoene, i norsk tid
- `src/jobber/` jobber som driften kjører om natten
- `docs/drift.md` miljøvariabler, jobber og logger
- `test/` kjøres med `npm test`

Roller: `foresatt` eier listene til sine egne barn. `verksmester` ser alt og merker ønsker som levert.

Kjør lokalt med `OKT_HEMMELIGHET=<noe langt og tilfeldig> npm start`. Retningslinjene for kode ligger hos fagrådet.
