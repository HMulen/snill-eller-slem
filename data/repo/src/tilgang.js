// Innlogging, roller og eierskap. Økten ligger i en signert informasjonskapsel
// som innloggingstjenesten setter. Her leser vi den bare.
import { createHmac, timingSafeEqual } from 'node:crypto';
import { konfig } from './konfig.js';
import { hentEn } from './db.js';
import { lagFeil } from './validering.js';

function signer(innhold) {
  return createHmac('sha256', konfig.oktHemmelighet).update(innhold).digest('base64url');
}

// Brukes av innloggingstjenesten og testene.
export function signerOkt(okt) {
  const innhold = Buffer.from(JSON.stringify(okt)).toString('base64url');
  return `${innhold}.${signer(innhold)}`;
}

function lesOkt(req) {
  const kapsel = (req.headers.cookie ?? '')
    .split(';')
    .map((del) => del.trim())
    .find((del) => del.startsWith('okt='));
  if (!kapsel) return null;
  const [innhold, signatur] = kapsel.slice('okt='.length).split('.');
  if (!innhold || !signatur) return null;
  const forventet = signer(innhold);
  if (forventet.length !== signatur.length) return null;
  if (!timingSafeEqual(Buffer.from(forventet), Buffer.from(signatur))) return null;
  const okt = JSON.parse(Buffer.from(innhold, 'base64url').toString('utf8'));
  return okt.utloper > Date.now() ? okt : null;
}

export function krevInnlogget(req, res, next) {
  const okt = lesOkt(req);
  if (!okt) return res.status(401).json({ feil: 'Du må logge inn' });
  req.bruker = { id: okt.brukerId, rolle: okt.rolle };
  next();
}

export function krevRolle(rolle) {
  return (req, res, next) => {
    if (req.bruker?.rolle !== rolle) return res.status(403).json({ feil: 'Du har ikke tilgang til dette' });
    next();
  };
}

// Foresatte eier listene til sine egne barn. Verksmestere kan se alle.
export function sjekkEier(bruker, liste) {
  if (bruker.rolle === 'verksmester') return;
  const barn = hentEn('SELECT foresatt_id FROM barn WHERE id = ?', [liste.barn_id]);
  if (!barn || barn.foresatt_id !== bruker.id) {
    throw lagFeil(403, 'Dette er ikke din ønskeliste');
  }
}
