// Sjekker det som kommer inn fra klienten før det når databasen.

// En feil med status blir sendt til brukeren som den er (se feilhåndtereren i app.js).
export function lagFeil(status, melding) {
  const feil = new Error(melding);
  feil.status = status;
  return feil;
}

const MAKS_TITTEL = 120;

export function validerOnske(onske) {
  if (!onske || typeof onske.tittel !== 'string') throw lagFeil(400, 'Ønsket må ha en tittel');
  const tittel = onske.tittel.trim();
  if (!tittel || tittel.length > MAKS_TITTEL) {
    throw lagFeil(400, `Tittelen må være mellom 1 og ${MAKS_TITTEL} tegn`);
  }
  const prioritet = Number(onske.prioritet ?? 3);
  if (!Number.isInteger(prioritet) || prioritet < 1 || prioritet > 5) {
    throw lagFeil(400, 'Prioritet er et heltall fra 1 til 5');
  }
  if (onske.lenke && !/^https:\/\//.test(onske.lenke)) {
    throw lagFeil(400, 'Lenken må starte med https://');
  }
  return { tittel, prioritet, lenke: onske.lenke ?? null };
}

export function validerId(verdi) {
  const id = Number(verdi);
  if (!Number.isInteger(id) || id < 1) throw lagFeil(400, 'Ugyldig id');
  return id;
}
