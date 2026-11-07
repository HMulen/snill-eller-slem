// Tar en sikkerhetskopi av databasen. Kjøres hver natt av driftens planlegger,
// se docs/drift.md. Kopiene ligger i sikkerhetskopier/ med datoen i navnet.
import Database from 'better-sqlite3';
import { mkdirSync } from 'node:fs';
import { konfig } from '../konfig.js';
import { loggHendelse } from '../logg.js';

const MAPPE = 'sikkerhetskopier';

export async function taSikkerhetskopi(na = new Date()) {
  mkdirSync(MAPPE, { recursive: true });
  const fil = `${MAPPE}/onskelisten-${na.toISOString().slice(0, 10)}.db`;
  const db = new Database(konfig.databasefil, { readonly: true });
  try {
    await db.backup(fil);
  } finally {
    db.close();
  }
  loggHendelse('sikkerhetskopi', { fil });
  return fil;
}

if (process.argv[1] === new URL(import.meta.url).pathname) {
  await taSikkerhetskopi();
}
