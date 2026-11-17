// Hendelsesfilen. Alt agentene gjør, skrives også som én linje per hendelse til
// logg/verksted.js i roten av repoet:
//
//   verksted({"n":1,"ms":0,"type":"start","agent":"verksmesteren",...});
//
// verkstedet.html leser filen hvert sekund og viser verkstedet mens det jobber:
// hvem som jobber, oppdrag som går mellom nissene, og tokens. Filen startes på
// nytt hver gang verksmesteren starter. VERKSTED_LOGG=0 i .env slår det av.
// Skrivingen skal aldri stoppe agenten, så feil her ignoreres.
import fs from 'node:fs';
import path from 'node:path';

const FIL = path.join(import.meta.dirname, '..', '..', 'logg', 'verksted.js');

let n = 0;
let start = Date.now();

const av = () => (process.env.VERKSTED_LOGG ?? '').trim() === '0';

// Når verksmesteren starter: tom fil, løpenummer og klokke fra null.
export function nyHendelsesfil() {
  n = 0;
  start = Date.now();
  if (av()) return;
  try {
    fs.mkdirSync(path.dirname(FIL), { recursive: true });
    fs.writeFileSync(FIL, '');
  } catch {
    // Ingen fil, ingen visning. Agenten kjører som før.
  }
}

// Feltene skrives i den rekkefølgen de står, likt i alle fem språk.
export function hendelse(type, felt) {
  if (av()) return;
  n += 1;
  const linje = { n, ms: Date.now() - start, type, ...felt };
  try {
    fs.appendFileSync(FIL, `verksted(${JSON.stringify(linje)});\n`);
  } catch {
    // Som over.
  }
}

// Kutter til høyst maks tegn (kodepunkter, så alle språkene teller likt).
export function kutt(tekst, maks) {
  const tegn = Array.from(String(tekst ?? ''));
  return tegn.length > maks ? `${tegn.slice(0, maks - 1).join('')}…` : tegn.join('');
}
