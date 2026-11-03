// Startpunktet: npm start -- "oppgaven din"
import { kjørAgent } from './agent.js';
import { verksmester, eksempelOppgave } from './verksted.js';

if (!process.env.ANTHROPIC_API_KEY) {
  console.error('Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.');
  process.exit(1);
}

const oppgave = process.argv.slice(2).join(' ') || eksempelOppgave;
console.log(`\n🎄 ${oppgave}\n`);

await kjørAgent({ ...verksmester, oppgave });
