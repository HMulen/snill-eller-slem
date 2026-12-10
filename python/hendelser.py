"""Hendelsesfilen. Alt agentene gjør, skrives også som én linje per hendelse til
logg/verksted.js i roten av repoet:

  verksted({"n":1,"ms":0,"type":"start","agent":"verksmesteren",...});

verkstedet.html leser filen hvert sekund og viser verkstedet mens det jobber:
hvem som jobber, oppdrag som går mellom nissene, og tokens. Filen startes på
nytt hver gang verksmesteren starter. VERKSTED_LOGG=0 i .env slår det av.
Skrivingen skal aldri stoppe agenten, så feil her ignoreres.
"""

import json
import os
import threading
import time
from pathlib import Path

_FIL = Path(__file__).resolve().parent.parent / "logg" / "verksted.js"

_lås = threading.Lock()
_n = 0
_start = time.monotonic()


def _av() -> bool:
    return os.environ.get("VERKSTED_LOGG", "").strip() == "0"


def ny_hendelsesfil() -> None:
    """Når verksmesteren starter: tom fil, løpenummer og klokke fra null."""
    global _n, _start
    with _lås:
        _n = 0
        _start = time.monotonic()
        if _av():
            return
        try:
            _FIL.parent.mkdir(parents=True, exist_ok=True)
            _FIL.write_text("", encoding="utf-8")
        except Exception:  # Ingen fil, ingen visning. Agenten kjører som før.
            pass


# Funksjoner som vil se hendelsene mens de skjer (juleskjermen). Får hver
# hendelse som en dict, også når filen er slått av.
lyttere = []


def hendelse(type_: str, **felt) -> None:
    """Feltene skrives i den rekkefølgen de står, likt i alle fem språk."""
    global _n
    for lytter in lyttere:
        try:
            lytter({"type": type_, **felt})
        except Exception:  # En lytter skal aldri stoppe agenten.
            pass
    if _av():
        return
    with _lås:
        _n += 1
        linje = {"n": _n, "ms": int((time.monotonic() - _start) * 1000), "type": type_, **felt}
        try:
            tekst = json.dumps(linje, ensure_ascii=False, separators=(",", ":"))
            with open(_FIL, "a", encoding="utf-8", newline="\n") as f:
                f.write(f"verksted({tekst});\n")
        except Exception:  # Som over.
            pass


def kutt(tekst, maks: int) -> str:
    """Kutter til høyst maks tegn (kodepunkter, så alle språkene teller likt)."""
    t = "" if tekst is None else str(tekst)
    return f"{t[: maks - 1]}…" if len(t) > maks else t
