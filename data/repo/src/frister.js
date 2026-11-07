// Datoene verkstedet styrer etter. Året regnes i norsk tid: en liste som lages
// i Bergen fem over tolv nyttårsnatten, hører til det nye året, selv om
// serveren står i en annen tidssone.
const TIDSSONE = 'Europe/Oslo';
const ETT_DOGN_MS = 24 * 60 * 60 * 1000;

export function innevarendeAr(na = new Date()) {
  return Number(new Intl.DateTimeFormat('en', { timeZone: TIDSSONE, year: 'numeric' }).format(na));
}

// Hele dager til julaften i år, sett fra Norge. 0 på julaften, negativt etterpå.
export function dagerTilJulaften(na = new Date()) {
  const idag = Date.parse(new Intl.DateTimeFormat('sv', { timeZone: TIDSSONE }).format(na));
  return Math.round((Date.UTC(innevarendeAr(na), 11, 24) - idag) / ETT_DOGN_MS);
}
