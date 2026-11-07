// Alt som varierer mellom miljøer, og alle hemmeligheter, leses herfra.
// Mangler en påkrevd variabel, stopper appen ved oppstart, ikke midt i desember.

function hent(navn, standard) {
  const verdi = process.env[navn] ?? standard;
  if (verdi === undefined || verdi === '') {
    throw new Error(`Mangler miljøvariabelen ${navn}`);
  }
  return verdi;
}

export const konfig = {
  port: Number(hent('PORT', '3000')),
  databasefil: hent('DATABASEFIL', 'onskelisten.db'),
  // Signerer innloggingsøktene. Settes i miljøet, også i testene.
  oktHemmelighet: hent('OKT_HEMMELIGHET'),
  // Sledeposten kjører pakkene ut på julaften. Avtalen er signert, integrasjonen kommer.
  sledepostenUrl: hent('SLEDEPOSTEN_URL', 'https://api.sledeposten.example/v2'),
  sledepostenNokkel: process.env.SLEDEPOSTEN_NOKKEL ?? null,
};
