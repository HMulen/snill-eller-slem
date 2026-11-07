# Drift av Ønskelisten

Eier: driften i verkstedet. Det som står her, er det driften faktisk har satt opp.

## Miljøvariabler

| Variabel | Påkrevd | Hva |
|---|---|---|
| `OKT_HEMMELIGHET` | Ja | Signerer innloggingsøktene. Roteres hver høst |
| `DATABASEFIL` | Nei | SQLite-filen, standard `onskelisten.db` |
| `PORT` | Nei | Standard 3000 |
| `SLEDEPOSTEN_URL` | Nei | API-et til Sledeposten |
| `SLEDEPOSTEN_NOKKEL` | Når integrasjonen er i bruk | Ligger i hvelvet til driften, aldri i koden |

## Nattlige jobber

Planleggeren kjører jobbene fra mappen til appen, med de samme miljøvariablene.

| Når | Kommando | Hva |
|---|---|---|
| 02:00 | `node src/jobber/sikkerhetskopi.js` | Sikkerhetskopi av databasen. Kopiene beholdes i 30 dager |

Nye jobber meldes til driften, som legger dem inn her og i planleggeren.

## Logger

Appen logger til standard ut. Driften samler loggen og beholder den i 90 dager.
`src/logg.js` tar bort personfeltene, så loggen kan deles med driften uten avtale.
