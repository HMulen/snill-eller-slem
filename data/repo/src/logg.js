// Logger hendelser i verkstedet uten personopplysninger. Felt som kan si hvem
// et barn er, tas bort før noe skrives, så loggen kan deles med driften.
const PERSONFELT = new Set(['fornavn', 'fodselsdato', 'adresse', 'postnummer', 'epost']);

export function loggHendelse(type, detaljer = {}) {
  const utenPersonfelt = Object.fromEntries(Object.entries(detaljer).filter(([felt]) => !PERSONFELT.has(felt)));
  console.info(`[hendelse] ${type} ${JSON.stringify(utenPersonfelt)}`);
}
