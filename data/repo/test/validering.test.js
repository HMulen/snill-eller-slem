// Validering uten app og database. Raskt å kjøre, og viser hva som er lov.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { validerId, validerOnske } from '../src/validering.js';

test('et ønske med bare tittel får prioritet 3 og ingen lenke', () => {
  assert.deepEqual(validerOnske({ tittel: '  Akebrett ' }), { tittel: 'Akebrett', prioritet: 3, lenke: null });
});

test('prioritet utenfor 1–5 avvises', () => {
  assert.throws(() => validerOnske({ tittel: 'Ski', prioritet: 6 }), { status: 400 });
  assert.throws(() => validerOnske({ tittel: 'Ski', prioritet: 1.5 }), { status: 400 });
});

test('lenke må være https', () => {
  assert.throws(() => validerOnske({ tittel: 'Ski', lenke: 'http://butikk.example/ski' }), { status: 400 });
  assert.equal(validerOnske({ tittel: 'Ski', lenke: 'https://butikk.example/ski' }).lenke, 'https://butikk.example/ski');
});

test('for lang tittel avvises', () => {
  assert.throws(() => validerOnske({ tittel: 'x'.repeat(121) }), { status: 400 });
});

test('id må være et positivt heltall', () => {
  assert.equal(validerId('7'), 7);
  for (const ugyldig of ['0', '-1', 'abc', '1.5']) assert.throws(() => validerId(ugyldig), { status: 400 });
});
