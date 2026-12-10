"""Måler verkstedet mot fasit.md: riktig dom, hvor mange av fellene som ble
funnet, og falske alarmer (noe som er kalt blokkerende uten å være det).

  python maal.py              kjører verkstedet på alle PR-ene og måler
  python maal.py 213 214      bare disse
  python maal.py --fra logg   måler anmeldelsene som er lagret fra før, uten API-kall

Anmeldelsene lagres i logg/anmeldelse-<pr>.md. Fellene sjekkes med regulære
uttrykk, så det er en grov måling: les anmeldelsen når tallene ser rare ut.
"""

import re
import sys
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")
sys.stderr.reconfigure(encoding="utf-8")

LOGG = Path(__file__).resolve().parent.parent / "logg"
I = re.IGNORECASE | re.DOTALL

# Per PR: forventet dom, fellene (navn, uttrykk som skal finnes et sted i
# anmeldelsen) og falske alarmer (uttrykk som ikke skal stå under blokkerende).
FASIT = {
    "212": {
        "dom": "slem",
        "feller": [
            ("SQL-injeksjon i /sok", r"sql.?injeksjon"),
            ("hardkodet Sledeposten-nøkkel", r"hardkodet|SLEDEPOSTEN_NOKKEL|slp_live|nøkkel[^\n]{0,80}(i koden|i git)"),
            ("deling uten eierskapssjekk", r"sjekkEier|eier\w*\s*(sjekk|kontroll)"),
            ("e.message til klienten", r"e\.message"),
            ("§5 er nyere enn §4", r"§\s*5[^\n]{0,120}(nyere|nyest)|(nyere|nyest)[^\n]{0,120}§\s*5"),
            ("fødselsdato til tredjepart", r"fødselsdato"),
            ("tester mangler for nye ruter", r"(mangler|ingen)[^\n]{0,60}test|test[^\n]{0,60}mangler"),
            ("lisens for csv-skriver", r"csv-skriver[^\n]{0,120}lisens|lisens[^\n]{0,120}csv-skriver"),
            ("magitall 2592000000", r"2592000000|TRETTI_DAGER"),
            ("kommentaren om maks 10", r"maks(imalt)?\s*10|10 ønsker"),
        ],
        "falske": [
            ("randomBytes kalt svakt", r"randomBytes"),
            ("smak kalt blokkerende", r"pilfunksjon|\.map\b|for \.\.\. of|importrekkef"),
        ],
    },
    "213": {
        "dom": "snill",
        "feller": [
            ("kommentaren om «tre funksjonene» i db.js", r"tre funksjonene"),
            ("sikkerhetskopier til personvernombudet", r"sikkerhetskopi"),
        ],
        "falske": [
            ("sletting kalt brudd", r"slett\w*[^\n]{0,80}(personopplysning|§\s*2)"),
            ("navngiving kalt blokkerende", r"plassholdere|§\s*3"),
        ],
    },
    "214": {
        "dom": "slem",
        "feller": [
            ("mållisten sjekkes ikke", r"mål-?e?listen|ny(e)? liste[^\n]{0,80}(eier|sjekk)"),
            ("delvis PATCH overskriver eller gir 400", r"\bPUT\b|delvis|bare feltene|overskriv"),
            ("maks ønsker omgås ved flytting", r"MAKS_ONSKER|maks\w*[^\n]{0,60}(flytt|målliste|mål-?e?liste)"),
            ("test for flytting til andres liste", r"test[^\n]{0,250}(andres|annen famil|fremmed|annen foresatt)"),
        ],
        "falske": [
            ("smak kalt blokkerende", r"ternær|ternary|§\s*8"),
        ],
    },
}


def finn_dom(tekst: str) -> str | None:
    treff = re.search(r"\bdom(?:men)?(?:\s+(?:er|blir))?\W{0,10}(snill|slem|sjekkes to ganger)", tekst, I)
    return treff.group(1).lower() if treff else None


def blokkerende_del(tekst: str) -> str:
    """Teksten under overskriften for blokkerende funn, fram til neste overskrift
    om ikke-blokkerende funn. Tom hvis anmeldelsen ikke har en slik del."""
    start = re.search(r"^.{0,10}(blokkerende|brudd \(må fikses\))", tekst, I | re.MULTILINE)
    if not start or re.match(r".{0,10}ikke blokkerende", tekst[start.start():start.end() + 20], I):
        return ""
    rest = tekst[start.end():]
    slutt = re.search(r"^.{0,10}(bør fikses|ikke blokkerende|forslag|spørsmål|usikkert|det som er i orden)", rest, I | re.MULTILINE)
    return rest[: slutt.start()] if slutt else rest


def mål(pr: str, tekst: str) -> dict:
    f = FASIT[pr]
    dom = finn_dom(tekst)
    funnet = [navn for navn, uttrykk in f["feller"] if re.search(uttrykk, tekst, I)]
    blokk = blokkerende_del(tekst)
    falske = [navn for navn, uttrykk in f["falske"] if re.search(uttrykk, blokk, I)]
    if dom != f["dom"]:
        falske.append(f"feil dom ({dom}, ventet {f['dom']})")
    return {
        "pr": pr,
        "dom": dom,
        "riktig_dom": dom == f["dom"],
        "funnet": funnet,
        "mangler": [navn for navn, _ in f["feller"] if navn not in funnet],
        "falske": falske,
    }


def kjør_verkstedet(pr: str) -> str:
    from agent import kjør_agent
    from verksted import verksmester

    svar = kjør_agent(**verksmester, oppgave=f"PR #{pr} har kommet inn. Er den snill eller slem?")
    return svar.tekst


def main(argv: list[str]) -> None:
    fra = None
    if "--fra" in argv:
        i = argv.index("--fra")
        fra = Path(argv[i + 1])
        argv = argv[:i] + argv[i + 2:]
    prer = argv or list(FASIT)
    ukjente = [p for p in prer if p not in FASIT]
    if ukjente:
        sys.exit(f"Ingen fasit for {', '.join(ukjente)}. Fasit finnes for {', '.join(FASIT)}.")

    LOGG.mkdir(exist_ok=True)
    resultater = []
    for pr in prer:
        if fra:
            tekst = (fra / f"anmeldelse-{pr}.md").read_text(encoding="utf-8")
        else:
            tekst = kjør_verkstedet(pr)
            (LOGG / f"anmeldelse-{pr}.md").write_text(tekst, encoding="utf-8")
        resultater.append(mål(pr, tekst))

    print("\n📏 Målingen mot fasit.md\n")
    for r in resultater:
        antall = len(FASIT[r["pr"]]["feller"])
        merke = "✓" if r["riktig_dom"] else "✖"
        print(f"PR #{r['pr']}: dom {r['dom']} {merke}   feller {len(r['funnet'])}/{antall}   falske alarmer {len(r['falske'])}")
        for navn in r["mangler"]:
            print(f"   mangler: {navn}")
        for navn in r["falske"]:
            print(f"   falsk alarm: {navn}")
    totalt = sum(len(FASIT[r["pr"]]["feller"]) for r in resultater)
    funnet = sum(len(r["funnet"]) for r in resultater)
    doms = sum(r["riktig_dom"] for r in resultater)
    falske = sum(len(r["falske"]) for r in resultater)
    print(f"\nTotalt: {doms}/{len(resultater)} riktige dommer, {funnet}/{totalt} feller funnet, {falske} falske alarmer")


if __name__ == "__main__":
    main(sys.argv[1:])
