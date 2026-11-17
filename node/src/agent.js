// Agentløkken. Hele «agent-greia» er dette: spør modellen, kjør verktøyene
// den ber om, send resultatene tilbake, gjenta til den er ferdig.
// En nisse er bare en agent som kjører den samme løkken på oppdrag fra en annen.
import path from 'node:path';
import { AsyncLocalStorage } from 'node:async_hooks';
import Anthropic from '@anthropic-ai/sdk';
import { hendelse, kutt, nyHendelsesfil } from './hendelser.js';

// .env ligger i roten av repoet, felles for node/ og python/.
try {
  process.loadEnvFile(path.join(import.meta.dirname, '..', '..', '.env'));
} catch {
  // Ingen .env. Da må ANTHROPIC_API_KEY være satt i miljøet.
}

export const MODELL = process.env.MODELL ?? 'claude-sonnet-5-5';

// Stopper en agent som går i ring før den brenner opp kostnadstaket.
// Gjelder per agent: verksmesteren og hver nisse har hver sine runder.
const MAX_ITERASJONER = Number(process.env.MAX_ITERASJONER ?? 10);

// Verksmesteren er nivå 0, nissene nivå 1. Nisser som setter ut jobb til egne
// nisser er nivå 2. Dypere enn det blir det fort nisser som kaller hverandre i ring.
const MAX_DYBDE = 2;

// Holder rede på hvor dypt vi er og hvem som ga oppdraget, så nissene får
// riktig innrykk i loggen uten at hvert verktøy må sende det videre.
const dybde = new AsyncLocalStorage();

// Tokenforbruket for hele kjøringen, alle agentene til sammen. Skrives ut når
// verksmesteren er ferdig, så dere ser hva flere nisser koster.
export const forbruk = { kall: 0, inn: 0, ut: 0 };

let klient;
export function hentKlient() {
  if (!process.env.ANTHROPIC_API_KEY) {
    throw new Error('Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.');
  }
  return (klient ??= new Anthropic());
}

export async function kjørAgent(oppsett) {
  const forelder = dybde.getStore();
  const nivå = (forelder?.nivå ?? -1) + 1;
  const navn = oppsett.navn ?? 'agent';
  if (nivå === 0) nyHendelsesfil();
  try {
    if (nivå > MAX_DYBDE) {
      throw new Error(`${oppsett.navn} er for dypt nede (nivå ${nivå}, maks ${MAX_DYBDE}). La verksmesteren fordele jobben i stedet.`);
    }
    hendelse('start', { agent: navn, ikon: oppsett.ikon ?? '🤖', niva: nivå, forelder: forelder?.navn ?? null, tekst: kutt(oppsett.oppgave, 300) });
    const svar = await løkke(oppsett, nivå);
    if (nivå === 0) {
      console.log(grå(`\n🎄 ${forbruk.kall} kall til modellen, ${tall(forbruk.inn)} tokens inn, ${tall(forbruk.ut)} ut`));
      hendelse('ferdig', { agent: navn, tekst: kutt(svar.tekst, 600), stoppet: svar.stoppet, ...forbruk });
    } else {
      hendelse('svar', { agent: navn, til: forelder.navn, tekst: kutt(svar.tekst, 300), stoppet: svar.stoppet });
    }
    return svar;
  } catch (e) {
    // Krasjet agenten, skal visningen likevel få vite at den er ferdig.
    if (nivå === 0) hendelse('ferdig', { agent: navn, tekst: kutt(e.message, 600), stoppet: 'feil', ...forbruk });
    else hendelse('svar', { agent: navn, til: forelder.navn, tekst: kutt(e.message, 300), stoppet: 'feil' });
    throw e;
  }
}

async function løkke({ navn = 'agent', ikon = '🤖', system, oppgave, verktøy = [] }, nivå) {
  const logg = lagLogg(navn, ikon, nivå);

  // Bare verktøy med en kjør-funksjon sendes til modellen. Stubbene blir med
  // av seg selv når dere implementerer dem.
  const aktive = verktøy.filter((v) => v.kjør);
  const etterNavn = new Map(aktive.map((v) => [v.definisjon.name, v]));

  if (nivå > 0) logg(`📨 ${kort(oppgave, 500)}`, grå);
  const messages = [{ role: 'user', content: oppgave }];
  let sisteTekst = '';

  for (let runde = 1; runde <= MAX_ITERASJONER; runde++) {
    const svar = await hentKlient().messages.create({
      model: MODELL,
      max_tokens: 16000,
      output_config: { effort: 'medium' },
      system,
      tools: aktive.map((v) => v.definisjon),
      messages,
    });

    messages.push({ role: 'assistant', content: svar.content });
    const inn = svar.usage.input_tokens + (svar.usage.cache_creation_input_tokens ?? 0) + (svar.usage.cache_read_input_tokens ?? 0);
    forbruk.kall += 1;
    forbruk.inn += inn;
    forbruk.ut += svar.usage.output_tokens;
    hendelse('tenker', { agent: navn, runde, inn, ut: svar.usage.output_tokens });

    const tekst = svar.content
      .filter((b) => b.type === 'text')
      .map((b) => b.text)
      .join('\n')
      .trim();
    if (tekst) {
      sisteTekst = tekst;
      // Det verksmesteren svarer til slutt, vises i sin helhet. Alt annet er
      // mellomregning og vises dempet, så loggen er til å følge med på.
      const ferdig = svar.stop_reason !== 'tool_use';
      if (ferdig && nivå === 0) logg(tekst);
      else logg(ferdig ? kort(tekst, 600) : tekst, grå);
    }

    if (svar.stop_reason === 'end_turn') return { tekst: sisteTekst, stoppet: null, runder: runde };
    if (svar.stop_reason === 'refusal') {
      logg(`✖ Modellen avslo (${svar.stop_details?.category ?? 'ukjent grunn'}).`, oransje);
      return { tekst: sisteTekst, stoppet: 'refusal', runder: runde };
    }
    if (svar.stop_reason === 'max_tokens') {
      logg('✖ Svaret ble kuttet (max_tokens).', oransje);
      return { tekst: sisteTekst, stoppet: 'max_tokens', runder: runde };
    }

    // Modellen kan be om flere verktøy samtidig. De kjøres ett og ett, og alle
    // resultatene må tilbake i én og samme melding.
    const kall = svar.content.filter((b) => b.type === 'tool_use');
    const resultater = [];
    for (const k of kall) {
      logg(oransje(`→ ${k.name}`) + grå(` ${kort(JSON.stringify(k.input), 200)}`));
      resultater.push(await dybde.run({ nivå, navn }, () => kjørVerktøy(etterNavn, k, logg, navn)));
    }
    messages.push({ role: 'user', content: resultater });
  }

  logg(`✖ Stoppet etter ${MAX_ITERASJONER} runder (MAX_ITERASJONER).`, oransje);
  return { tekst: sisteTekst, stoppet: 'max_iterasjoner', runder: MAX_ITERASJONER };
}

// agent er den som kaller verktøyet. Er verktøyet en nisse, blir det et oppdrag
// i hendelsesfilen. Nissen skriver selv når den starter og svarer.
async function kjørVerktøy(etterNavn, kall, logg, agent) {
  const v = etterNavn.get(kall.name);
  const verktøyHendelse = (feil) =>
    hendelse('verktoy', { agent, verktoy: kall.name, input: kutt(JSON.stringify(kall.input), 200), feil });
  if (!v) {
    verktøyHendelse(true);
    return feil(kall, `Ukjent verktøy «${kall.name}». Gyldige: ${[...etterNavn.keys()].join(', ')}`, logg);
  }
  if (v.nisse) {
    const oppdrag = kall.input?.oppdrag;
    hendelse('oppdrag', { agent, til: v.nisse, verktoy: kall.name, tekst: kutt(typeof oppdrag === 'string' ? oppdrag : '', 300) });
  }
  try {
    const resultat = await v.kjør(kall.input);
    const tekst = typeof resultat === 'string' ? resultat : JSON.stringify(resultat, null, 2);
    if (!v.nisse) verktøyHendelse(false);
    logg(`  ✓ ${kall.name}: ${tekst.length} tegn tilbake`, grønn);
    return { type: 'tool_result', tool_use_id: kall.id, content: tekst };
  } catch (e) {
    if (!v.nisse) verktøyHendelse(true);
    return feil(kall, e.message, logg);
  }
}

function feil(kall, melding, logg) {
  logg(`  ✖ ${kall.name}: ${melding}`, oransje);
  return { type: 'tool_result', tool_use_id: kall.id, content: melding, is_error: true };
}

// ── Logg ──
// Hver agent får sin farge og sitt innrykk, så overleveringene synes:
//   🎅 verksmesteren → spor_kalendernissen
//     📅 kalendernissen → les_kalender

const FARGER = [208, 39, 141, 70, 214, 45, 170, 118];
const grå = (t) => `\x1b[90m${t}\x1b[0m`;
const oransje = (t) => `\x1b[38;5;208m${t}\x1b[0m`;
const grønn = (t) => `\x1b[32m${t}\x1b[0m`;

function lagLogg(navn, ikon, nivå) {
  const sum = [...navn].reduce((s, t) => s + t.codePointAt(0), 0);
  const merke = `${'  '.repeat(nivå)}\x1b[38;5;${FARGER[sum % FARGER.length]}m${ikon} ${navn}\x1b[0m`;
  return (tekst, stil = (t) => t) => {
    for (const linje of tekst.split('\n')) console.log(`${merke} ${stil(linje)}`);
  };
}

const tall = (n) => String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ' ');

function kort(tekst, maks) {
  const t = String(tekst ?? '');
  return t.length > maks ? `${t.slice(0, maks)} … (${t.length} tegn)` : t;
}
