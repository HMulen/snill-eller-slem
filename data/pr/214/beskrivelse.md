# Endre og flytte ønsker

**PR #214** · `endre-onsker` → `main`
**Forfatter:** Synne Sølvberg (synne.solvberg@verkstedet.example)
**Opprettet:** 10. desember 2026

## Hva

- Foresatte kan endre et ønske (`PATCH /onsker/:onskeId`). Send bare feltene du vil endre: `tittel`, `prioritet` eller `lenke`.
- Med `listeId` flyttes ønsket til en annen liste, for eksempel til lillesøster når storebror har ønsket seg det samme to ganger.
- Ønsker som er levert, kan ikke endres.

## Hvorfor

Foresatte sletter et ønske og legger det inn på nytt for å rette en skrivefeil. Da mister ønsket plassen sin i køen hos verkstedet, som går etter prioritet og når ønsket kom inn. Det var 37 henvendelser om dette i november.

## Testing

- Endring, flytting til et søsken, og at andre foresatte ikke kan endre ønsket.
- `npm test` er grønn lokalt.
