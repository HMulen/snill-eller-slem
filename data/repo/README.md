# Ønskelista

Tjenesten der foresatte legger inn ønskelistene til barna, og der verkstedet ser hva som skal lages og leveres.

- `src/app.js` setter sammen appen, ruterne og den felles feilhåndtereren
- `src/ruter/` én fil per ressurs
- `src/tilgang.js` innlogging, roller og eierskap
- `src/db.js` SQLite og tabellene
- `src/konfig.js` alt som leses fra miljøet
- `test/` kjøres med `npm test`

Roller: `foresatt` eier listene til sine egne barn. `verksmester` ser alt og merker ønsker som levert.

Kjør lokalt med `OKT_HEMMELIGHET=<noe langt og tilfeldig> npm start`. Retningslinjene for kode ligger hos fagrådet.
