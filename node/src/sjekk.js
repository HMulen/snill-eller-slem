// npm run sjekk: ett kort kall som viser at nøkkelen og modellen virker,
// eller sier hva som er galt. Kjør den før start, ikke etter.
import Anthropic from '@anthropic-ai/sdk';
import { MODELL, hentKlient } from './agent.js';

const adresse = process.env.ANTHROPIC_BASE_URL ?? 'https://api.anthropic.com';
console.log(`Modell:  ${MODELL}`);
console.log(`Adresse: ${adresse}`);

try {
  const svar = await hentKlient().messages.create({
    model: MODELL,
    max_tokens: 1000,
    output_config: { effort: 'low' },
    messages: [{ role: 'user', content: 'Svar med ett ord: ok' }],
  });
  const tekst = svar.content.find((b) => b.type === 'text')?.text.trim() ?? '';
  console.log(`\n✓ Det virker. Modellen svarte «${tekst}». God jul i verkstedet.`);
} catch (e) {
  console.error(`\n✖ ${forklar(e)}`);
  process.exit(1);
}

function forklar(e) {
  if (e instanceof Anthropic.AuthenticationError) {
    return 'Nøkkelen ble avvist (401). Sjekk at hele nøkkelen er limt inn i .env, uten mellomrom eller anførselstegn.';
  }
  if (e instanceof Anthropic.PermissionDeniedError) {
    return `Nøkkelen har ikke tilgang (403): ${e.message}`;
  }
  if (e instanceof Anthropic.NotFoundError) {
    return `Fant ikke modellen «${MODELL}» (404). Sett MODELL i .env til en modell nøkkelen har tilgang til.`;
  }
  if (e instanceof Anthropic.RateLimitError) {
    return 'For mange kall eller kostnadstaket er nådd (429). Vent litt, eller si fra til arrangørene.';
  }
  if (e instanceof Anthropic.APIConnectionError) {
    return `Kom ikke fram til ${adresse}. Sjekk nettet, VPN og eventuell proxy.`;
  }
  if (e instanceof Anthropic.APIError) {
    return `API-et svarte ${e.status}: ${e.message}`;
  }
  return e.message;
}
