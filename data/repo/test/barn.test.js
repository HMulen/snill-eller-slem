// Barna til den innloggede foresatte. Samme oppsett som onsker.test.js.
import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';

process.env.DATABASEFIL = ':memory:';
process.env.OKT_HEMMELIGHET = 'nissetest-0f3c9a7e5b1d4c8a9e2f6b0d7a3c5e1f';

const { app } = await import('../src/app.js');
const { signerOkt } = await import('../src/tilgang.js');

const FORESATT = { brukerId: 20, rolle: 'foresatt' };
const ANNEN_FORESATT = { brukerId: 21, rolle: 'foresatt' };

let server;
let base;

before(() => {
  server = app.listen(0);
  base = `http://localhost:${server.address().port}`;
});

after(() => server.close());

function kall(metode, sti, okt, body) {
  const headers = { 'content-type': 'application/json' };
  if (okt) headers.cookie = `okt=${signerOkt({ ...okt, utloper: Date.now() + 60_000 })}`;
  return fetch(base + sti, { method: metode, headers, body: body && JSON.stringify(body) });
}

test('foresatt kan registrere et barn og lage en liste', async () => {
  const barn = await kall('POST', '/barn', FORESATT, {
    fornavn: 'Testbarn',
    fodselsdato: '2019-03-01',
    adresse: 'Testveien 2',
    postnummer: '0002',
  });
  assert.equal(barn.status, 201);
  const { id } = await barn.json();
  const liste = await kall('POST', `/barn/${id}/lister`, FORESATT);
  assert.equal(liste.status, 201);
});

test('postnummer må ha fire sifre', async () => {
  const svar = await kall('POST', '/barn', FORESATT, { fornavn: 'Testbarn', fodselsdato: '2019-03-01', adresse: 'Testveien 2', postnummer: '2' });
  assert.equal(svar.status, 400);
});

test('andre foresatte kan ikke lage liste til barnet', async () => {
  const barn = await kall('POST', '/barn', FORESATT, { fornavn: 'Testbarn', fodselsdato: '2019-03-01', adresse: 'Testveien 2', postnummer: '0002' });
  const { id } = await barn.json();
  const svar = await kall('POST', `/barn/${id}/lister`, ANNEN_FORESATT);
  assert.equal(svar.status, 404);
});

test('listen over barn viser ikke adressen', async () => {
  const svar = await kall('GET', '/barn', FORESATT);
  const barn = await svar.json();
  assert.ok(barn.length > 0);
  assert.ok(barn.every((b) => !('adresse' in b)));
});
