# Del ønskelisten med familien, søk i ønskene og leveringsliste til Sledeposten

**PR #212** · `deling-og-eksport` → `main`
**Forfatter:** Marte Mandelid (marte.mandelid@verkstedet.example)
**Opprettet:** 8. desember 2026

## Hva

- Foresatte kan lage en delingslenke til ønskelisten (`POST /deling/lister/:listeId`). Familien åpner den uten å logge inn (`GET /deling/:token`) og ser fornavn og ønsker, ikke adresse. Lenken går ut etter 30 dager.
- Verksmesteren kan søke i alle ønsker og se hvor mange som ønsker seg det samme (`GET /onsker/sok?q=`).
- Verksmesteren kan sende leveringslisten til Sledeposten som CSV (`POST /eksport/sledeposten`). Sledeposten har bedt om fødselsdato, fordi de sorterer pakkene etter alder på sleden.
- Ønskelisten kan filtreres til bare ønsker som ikke er levert (`GET /onsker/lister/:listeId?apne=1`).
- Maks antall ønsker per liste er økt fra 10 til 25, som verkstedet ba om.

## Hvorfor

Besteforeldre ringer verkstedet for å høre hva barnebarna ønsker seg. Det er 412 samtaler hittil i desember. Sledeposten vil ha leveringslisten innen 15. desember.

## Avhengigheter

Ny: `csv-skriver`. CSV med semikolon, anførselstegn og linjeskift i titlene er vondt å skrive selv, og den gjør jobben på én linje.

## Testing

- Tester lagt til for alt nytt.
- `npm test` er grønn lokalt.
