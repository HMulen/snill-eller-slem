"""python -m sjekk: ett kort kall som viser at nøkkelen og modellen virker,
eller sier hva som er galt. Kjør den før start, ikke etter.
"""

import os
import sys

# Windows-konsollen bruker cp1252 og krasjer på æøå og emoji.
sys.stdout.reconfigure(encoding="utf-8")
sys.stderr.reconfigure(encoding="utf-8")

import anthropic

from agent import MODELL, hent_klient

adresse = os.environ.get("ANTHROPIC_BASE_URL", "https://api.anthropic.com")


def forklar(e: Exception) -> str:
    if isinstance(e, anthropic.AuthenticationError):
        return "Nøkkelen ble avvist (401). Sjekk at hele nøkkelen er limt inn i .env, uten mellomrom eller anførselstegn."
    if isinstance(e, anthropic.PermissionDeniedError):
        return f"Nøkkelen har ikke tilgang (403): {e}"
    if isinstance(e, anthropic.NotFoundError):
        return f"Fant ikke modellen «{MODELL}» (404). Sett MODELL i .env til en modell nøkkelen har tilgang til."
    if isinstance(e, anthropic.RateLimitError):
        return "For mange kall eller kostnadstaket er nådd (429). Vent litt, eller si fra til arrangørene."
    if isinstance(e, anthropic.APIConnectionError):
        return f"Kom ikke fram til {adresse}. Sjekk nettet, VPN og eventuell proxy."
    if isinstance(e, anthropic.APIStatusError):
        return f"API-et svarte {e.status_code}: {e}"
    return str(e)


print(f"Modell:  {MODELL}")
print(f"Adresse: {adresse}")

try:
    svar = hent_klient().messages.create(
        model=MODELL,
        max_tokens=1000,
        output_config={"effort": "low"},
        messages=[{"role": "user", "content": "Svar med ett ord: ok"}],
    )
except Exception as e:
    sys.exit(f"\n✖ {forklar(e)}")

tekst = next((b.text.strip() for b in svar.content if b.type == "text"), "")
print(f"\n✓ Det virker. Modellen svarte «{tekst}». God jul i verkstedet.")
