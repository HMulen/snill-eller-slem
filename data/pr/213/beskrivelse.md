# Rydd bort gamle ønskelister

**PR #213** · `rydd-gamle-lister` → `main`
**Forfatter:** Torbjørn Tindeland (torbjorn.tindeland@verkstedet.example)
**Opprettet:** 9. desember 2026

## Hva

- Ny jobb, `src/jobber/rydd-gamle-lister.js`, som sletter ønskelistene som er eldre enn de to siste årene, med ønskene på dem. Barn som da ikke har noen liste igjen, slettes også, med fødselsdato og adresse.
- `--provekjoring` viser hvor mye som ville blitt slettet, uten å slette noe.
- `transaksjon()` i `src/db.js`, så ryddingen enten skjer helt eller ikke i det hele tatt.

## Hvorfor

Fagrådet la inn §9 Oppbevaring i retningslinjene 18. november. Vi har fortsatt lister fra 2024 og eldre, med adressene til 1 130 barn som ikke har vært innom siden.

## Drift

Jobben skal kjøres hver natt. Driften legger den inn i planleggeren når PR-en er flettet.

## Testing

- `test/rydding.test.js`: prøvekjøring, sletting, og at barn med en nyere liste og nye barn uten liste blir stående.
- `npm test` er grønn lokalt.
