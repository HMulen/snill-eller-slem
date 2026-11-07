// Testene kjører mot en database i minnet. Miljøet settes før appen importeres,
// fordi konfig.js leser det ved oppstart.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';

process.env.DATABASEFIL = ':memory:';
process.env.OKT_HEMMELIGHET = 'nissetest-0f3c9a7e5b1d4c8a9e2f6b0d7a3c5e1f';

const { app } = await import('../src/app.js');
const { utfor } = await import('../src/db.js');
const { signerOkt } = await import('../src/tilgang.js');

const FORESATT = { brukerId: 10, rolle: 'foresatt' };
const ANNEN_FORESATT = { brukerId: 11, rolle: 'foresatt' };

let server;
let base;

before(() => {
  utfor('INSERT INTO barn (id, foresatt_id, fornavn, fodselsdato, adresse, postnummer) VALUES (?, ?, ?, ?, ?, ?)', [
    1, 10, 'Testbarn', '2018-12-24', 'Testveien 1', '0001',
  ]);
  utfor('INSERT INTO lister (id, barn_id, ar) VALUES (?, ?, ?)', [1, 1, 2026]);
  server = app.listen(0);
  base = `http://localhost:${server.address().port}`;
});

after(() => server.close());

function kall(metode, sti, okt, body) {
  const headers = { 'content-type': 'application/json' };
  if (okt) headers.cookie = `okt=${signerOkt({ ...okt, utloper: Date.now() + 60_000 })}`;
  return fetch(base + sti, { method: metode, headers, body: body && JSON.stringify(body) });
}

test('foresatt kan legge til et ønske', async () => {
  const svar = await kall('POST', '/onsker/lister/1', FORESATT, { tittel: 'Akebrett', prioritet: 1 });
  assert.equal(svar.status, 201);
});

test('ønske uten tittel gir 400', async () => {
  const svar = await kall('POST', '/onsker/lister/1', FORESATT, { prioritet: 2 });
  assert.equal(svar.status, 400);
});

test('andre foresatte får ikke se listen', async () => {
  const svar = await kall('GET', '/onsker/lister/1', ANNEN_FORESATT);
  assert.equal(svar.status, 403);
});

test('uten innlogging gir 401', async () => {
  const svar = await kall('GET', '/onsker/lister/1');
  assert.equal(svar.status, 401);
});
