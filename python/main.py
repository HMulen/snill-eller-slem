"""Startpunktet: python main.py "oppgaven din" """

import os
import sys

# Windows-konsollen bruker cp1252 og krasjer på æøå og emoji.
sys.stdout.reconfigure(encoding="utf-8")
sys.stderr.reconfigure(encoding="utf-8")

from agent import kjør_agent
from verksted import eksempel_oppgave, verksmester

if not os.environ.get("ANTHROPIC_API_KEY"):
    sys.exit("Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.")

oppgave = " ".join(sys.argv[1:]) or eksempel_oppgave
print(f"\n🎄 {oppgave}\n", flush=True)

kjør_agent(**verksmester, oppgave=oppgave)
