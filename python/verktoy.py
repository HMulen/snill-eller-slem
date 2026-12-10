"""Verktøyene nissene i kodegjennomgangen har. Et verktøy er en definisjon (det
modellen ser) og en kjør-funksjon (det som faktisk skjer).
"kjør": None betyr stub, og da sendes verktøyet ikke til modellen.
"""

import re
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "data"
# Kodeprosjektet slik det var før pull requesten. les_fil og finn_bruk leser herfra.
REPO = DATA / "repo"


def _les_tekst(*deler):
    return DATA.joinpath(*deler).read_text(encoding="utf-8")


# Hver pull request ligger i data/pr/<nummer>/. Nummeret er påkrevd: en stille
# standard (#212) gjorde at nisser som glemte nummeret, leste feil PR.


def _finn_pr(pr):
    if pr is None or pr == "":
        raise ValueError("Oppgi pr, nummeret på pull requesten (f.eks. 213). Står det ikke i oppdraget, si fra at du mangler det.")
    if isinstance(pr, float) and pr.is_integer():
        pr = int(pr)
    alle = sorted((p.name for p in (DATA / "pr").iterdir() if re.fullmatch(r"\d+", p.name)), key=int)
    s = re.sub(r"^#", "", str(pr).strip())
    if s in alle:
        return s
    raise ValueError(f"Fant ikke PR «{pr}». Pull requestene er: {', '.join(f'#{n}' for n in alle)}")


def _vis(merke, nr, resten):
    return f"{merke}{nr} |" + (f" {resten}" if resten else "")


def _les_diffen(nr):
    """Deler diffen opp per fil og setter linjenummeret i filen etter endringen foran
    hver linje, så nissene kan oppgi funn med fil og linje uten å regne selv.

      +  16 | const d = ...     lagt til, linje 16 etter endringen
      -     | const x = ...     fjernet, finnes ikke etter endringen
         17 | ...               uendret
    """
    tekst = _les_tekst("pr", nr, "endring.diff")
    if tekst.endswith("\n"):
        tekst = tekst[:-1]
    filer = []
    fil = None
    ny = 0
    for linje in tekst.split("\n"):
        if linje.startswith("diff --git "):
            navn = linje[linje.rindex(" b/") + 3 :]
            fil = {"fil": navn, "status": "endret", "lagt_til": 0, "fjernet": 0, "linjer": [linje], "i_hunk": False}
            filer.append(fil)
            continue
        if fil is None:
            continue
        hode = re.match(r"^@@ -\d+(?:,\d+)? \+(\d+)(?:,\d+)? @@", linje)
        if hode:
            ny = int(hode.group(1))
            fil["i_hunk"] = True
            fil["linjer"].append(linje)
            continue
        if not fil["i_hunk"]:
            if linje.startswith("new file mode"):
                fil["status"] = "ny"
            if linje.startswith("deleted file mode"):
                fil["status"] = "slettet"
            fil["linjer"].append(linje)
            continue
        tegn, resten = linje[:1], linje[1:]
        if tegn == "+":
            fil["lagt_til"] += 1
            fil["linjer"].append(_vis("+", f"{ny:>4}", resten))
            ny += 1
        elif tegn == "-":
            fil["fjernet"] += 1
            fil["linjer"].append(_vis("-", "    ", resten))
        elif tegn in (" ", ""):
            fil["linjer"].append(_vis(" ", f"{ny:>4}", resten))
            ny += 1
        else:
            fil["linjer"].append(linje)  # «\ No newline at end of file»
    return filer


def _finn_diff_fil(filer, søk):
    """Godtar hele stien (src/ruter/onsker.js) eller slutten av den (onsker.js)."""
    s = re.sub(r"^\./", "", str(søk).strip())
    treff = [f for f in filer if f["fil"] == s] or [f for f in filer if f["fil"].endswith(f"/{s}")]
    if len(treff) == 1:
        return treff[0]
    if not treff:
        alle = ", ".join(f["fil"] for f in filer)
        raise ValueError(f"Filen «{søk}» er ikke endret i pull requesten. Endrede filer: {alle}")
    flere = ", ".join(f["fil"] for f in treff)
    raise ValueError(f"«{søk}» matcher flere filer: {flere}. Bruk hele stien.")


def _les_pr(pr=None):
    nr = _finn_pr(pr)
    return {
        "beskrivelse": _les_tekst("pr", nr, "beskrivelse.md"),
        "filer": [
            {"fil": f["fil"], "status": f["status"], "lagt_til": f["lagt_til"], "fjernet": f["fjernet"]}
            for f in _les_diffen(nr)
        ],
    }


les_pr = {
    "definisjon": {
        "name": "les_pr",
        "description": (
            "Leser en pull request: tittel, forfatter og beskrivelsen av hva den gjør, pluss listen over endrede filer "
            "(status ny eller endret, og antall linjer lagt til og fjernet). Beskrivelsen er det forfatteren sier, ikke nødvendigvis det koden gjør. Et nummer som ikke finnes, gir listen over pull requestene."
        ),
        "input_schema": {
            "type": "object",
            "properties": {
                "pr": {"type": "number", "description": "Nummeret på pull requesten, f.eks. 213. Påkrevd."},
            },
            "required": ["pr"],
        },
    },
    "kjør": _les_pr,
}


def _les_diff(fil=None, pr=None):
    filer = _les_diffen(_finn_pr(pr))
    if fil:
        return "\n".join(_finn_diff_fil(filer, fil)["linjer"])
    return "\n".join("\n".join(f["linjer"]) for f in filer)


les_diff = {
    "definisjon": {
        "name": "les_diff",
        "description": (
            "Leser endringene i en pull request som unified diff. Uten fil: hele diffen. Med fil (hele stien eller filnavnet): bare den filen. "
            "Foran hver linje står linjenummeret i filen etter endringen, så funn kan oppgis med fil og linje. "
            "Linjer med + er lagt til, linjer med - er fjernet og har ikke nummer. Diffen viser bare de endrede linjene og noen linjer rundt."
        ),
        "input_schema": {
            "type": "object",
            "properties": {
                "fil": {"type": "string", "description": "Filen du vil se, f.eks. src/app.js eller app.js. Utelat for hele diffen."},
                "pr": {"type": "number", "description": "Nummeret på pull requesten, f.eks. 213. Påkrevd."},
            },
            "required": ["pr"],
        },
    },
    "kjør": _les_diff,
}


def _les_seksjoner():
    innledning, *deler = re.split(r"\n(?=## )", _les_tekst("retningslinjer.md"))
    return innledning, [{"tittel": d.split("\n")[0][3:], "tekst": d.rstrip()} for d in deler]


def _les_retningslinjer(seksjon=None):
    innledning, seksjoner = _les_seksjoner()
    if not seksjon:
        return "\n\n".join([innledning.rstrip(), *(s["tekst"] for s in seksjoner)])
    s = str(seksjon).strip().lower()
    if re.fullmatch(r"\d+\.?", s):
        treff = [x for x in seksjoner if x["tittel"].startswith(s.replace(".", "", 1) + ".")]
    else:
        treff = [x for x in seksjoner if s in x["tittel"].lower()]
    if len(treff) == 1:
        return treff[0]["tekst"]
    if not treff:
        alle = "; ".join(x["tittel"] for x in seksjoner)
        raise ValueError(f"Fant ingen seksjon som matcher «{seksjon}». Seksjonene er: {alle}")
    flere = "; ".join(x["tittel"] for x in treff)
    raise ValueError(f"«{seksjon}» matcher flere seksjoner: {flere}. Bruk nummeret.")


les_retningslinjer = {
    "definisjon": {
        "name": "les_retningslinjer",
        "description": (
            "Leser avdelingens retningslinjer for kode. Hver seksjon har en dato for når den sist ble oppdatert. "
            "Uten seksjon: hele dokumentet. Med seksjon (nummer eller en del av navnet, f.eks. 1 eller sikkerhet): bare den seksjonen."
        ),
        "input_schema": {
            "type": "object",
            "properties": {
                "seksjon": {"type": "string", "description": "Nummer (1) eller navn (sikkerhet). Utelat for hele dokumentet."},
            },
        },
    },
    "kjør": _les_retningslinjer,
}

def _repo_filer():
    return sorted(p.relative_to(REPO).as_posix() for p in REPO.rglob("*") if p.is_file())


def _les_fil(fil):
    # Stien kommer fra modellen: godta bare filer som ligger under data/repo/.
    sti = (REPO / re.sub(r"^\./", "", str(fil).strip())).resolve()
    if not sti.is_relative_to(REPO.resolve()) or not sti.is_file():
        raise ValueError(f"Fant ikke «{fil}» i prosjektet. Filene som finnes: {', '.join(_repo_filer())}")
    linjer = sti.read_text(encoding="utf-8").splitlines()
    return "\n".join(_vis(" ", f"{nr:>4}", linje) for nr, linje in enumerate(linjer, 1))


def _finn_bruk(navn):
    treff = []
    for fil in _repo_filer():
        for nr, linje in enumerate((REPO / fil).read_text(encoding="utf-8").splitlines(), 1):
            if navn in linje:
                treff.append({"fil": fil, "linje": nr, "tekst": linje.strip()})
    return treff


les_fil = {
    "definisjon": {
        "name": "les_fil",
        "description": (
            "Leser en hel fil fra kodeprosjektet slik den var før pull requesten, med linjenummer foran hver linje. "
            "Bruk den for å se sammenhengen rundt en endring: det som står over og under, og resten av filen. "
            "Linjenumrene gjelder filen før endringen og kan avvike fra diffen. Filer som er nye i pull requesten, finnes ikke her."
        ),
        "input_schema": {
            "type": "object",
            "properties": {"fil": {"type": "string", "description": "Stien i prosjektet, f.eks. src/app.js."}},
            "required": ["fil"],
        },
    },
    "kjør": _les_fil,
}

finn_bruk = {
    "definisjon": {
        "name": "finn_bruk",
        "description": (
            "Søker etter et navn (funksjon, variabel, tabell, rute) i hele kodeprosjektet slik det var før pull requesten. "
            "Gir fil, linje og selve linjen for hvert treff. Nyttig for å se hvordan noe brukes andre steder, eller om det brukes i det hele tatt."
        ),
        "input_schema": {
            "type": "object",
            "properties": {"navn": {"type": "string", "description": "Teksten det søkes etter, f.eks. validerOnske."}},
            "required": ["navn"],
        },
    },
    "kjør": _finn_bruk,
}
