// Tynn innpakning rundt SQLite. Alle spørringer går gjennom de tre funksjonene
// nederst, med verdiene som egen liste, aldri inne i SQL-teksten.
import Database from 'better-sqlite3';
import { konfig } from './konfig.js';

const db = new Database(konfig.databasefil);
db.pragma('journal_mode = WAL');
db.pragma('foreign_keys = ON');

db.exec(`
  CREATE TABLE IF NOT EXISTS barn (
    id INTEGER PRIMARY KEY,
    foresatt_id INTEGER NOT NULL,
    fornavn TEXT NOT NULL,
    fodselsdato TEXT NOT NULL,
    adresse TEXT NOT NULL,
    postnummer TEXT NOT NULL
  );
  CREATE TABLE IF NOT EXISTS lister (
    id INTEGER PRIMARY KEY,
    barn_id INTEGER NOT NULL REFERENCES barn(id),
    ar INTEGER NOT NULL,
    opprettet TEXT NOT NULL DEFAULT (datetime('now'))
  );
  CREATE TABLE IF NOT EXISTS onsker (
    id INTEGER PRIMARY KEY,
    liste_id INTEGER NOT NULL REFERENCES lister(id),
    tittel TEXT NOT NULL,
    lenke TEXT,
    prioritet INTEGER NOT NULL DEFAULT 3,
    levert INTEGER NOT NULL DEFAULT 0,
    opprettet TEXT NOT NULL DEFAULT (datetime('now'))
  );
`);

export function hentAlle(sql, parametere = []) {
  return db.prepare(sql).all(...parametere);
}

export function hentEn(sql, parametere = []) {
  return db.prepare(sql).get(...parametere);
}

export function utfor(sql, parametere = []) {
  return db.prepare(sql).run(...parametere);
}
