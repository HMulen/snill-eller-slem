// Barna til den innloggede foresatte, og nye ønskelister til dem.
import { Router } from 'express';
import { hentAlle, hentEn, utfor } from '../db.js';
import { innevarendeAr } from '../frister.js';
import { loggHendelse } from '../logg.js';
import { validerId } from '../validering.js';

export const barnRuter = Router();

barnRuter.get('/', (req, res) => {
  try {
    const barn = hentAlle('SELECT id, fornavn, fodselsdato FROM barn WHERE foresatt_id = ? ORDER BY fornavn', [
      req.bruker.id,
    ]);
    res.json(barn);
  } catch (e) {
    res.status(500).json({ feil: e.message });
  }
});

barnRuter.post('/', (req, res) => {
  try {
    const { fornavn, fodselsdato, adresse, postnummer } = req.body ?? {};
    if (!fornavn || !fodselsdato || !adresse || !/^\d{4}$/.test(postnummer ?? '')) {
      return res.status(400).json({ feil: 'Fornavn, fødselsdato, adresse og postnummer (fire sifre) må fylles ut' });
    }
    const { lastInsertRowid } = utfor(
      'INSERT INTO barn (foresatt_id, fornavn, fodselsdato, adresse, postnummer) VALUES (?, ?, ?, ?, ?)',
      [req.bruker.id, fornavn, fodselsdato, adresse, postnummer],
    );
    loggHendelse('barn_registrert', { barnId: lastInsertRowid, foresattId: req.bruker.id });
    res.status(201).json({ id: lastInsertRowid });
  } catch (e) {
    res.status(500).json({ feil: e.message });
  }
});

barnRuter.post('/:barnId/lister', (req, res) => {
  try {
    const barnId = validerId(req.params.barnId);
    const barn = hentEn('SELECT id FROM barn WHERE id = ? AND foresatt_id = ?', [barnId, req.bruker.id]);
    if (!barn) return res.status(404).json({ feil: 'Fant ikke barnet' });
    const { lastInsertRowid } = utfor('INSERT INTO lister (barn_id, ar) VALUES (?, ?)', [barnId, innevarendeAr()]);
    res.status(201).json({ id: lastInsertRowid });
  } catch (e) {
    res.status(500).json({ feil: e.message });
  }
});
