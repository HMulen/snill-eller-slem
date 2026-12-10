"""Agentløkken. Hele «agent-greia» er dette: spør modellen, kjør verktøyene
den ber om, send resultatene tilbake, gjenta til den er ferdig.
En nisse er bare en agent som kjører den samme løkken på oppdrag fra en annen.
"""

import inspect
import json
import os
import threading
from concurrent.futures import ThreadPoolExecutor
from contextvars import ContextVar, copy_context
from dataclasses import dataclass
from pathlib import Path

import anthropic

from hendelser import hendelse, kutt, ny_hendelsesfil


def _les_env(fil: Path) -> None:
    """Leser .env uten ekstra pakker. Det som alt står i miljøet, vinner."""
    if not fil.exists():
        return
    for linje in fil.read_text(encoding="utf-8").splitlines():
        linje = linje.strip()
        if not linje or linje.startswith("#") or "=" not in linje:
            continue
        nøkkel, verdi = linje.split("=", 1)
        os.environ.setdefault(nøkkel.strip(), verdi.strip().strip("\"'"))


# .env ligger i roten av repoet, felles for node/ og python/.
_les_env(Path(__file__).resolve().parent.parent / ".env")

MODELL = os.environ.get("MODELL", "claude-sonnet-5-5")

# Stopper en agent som går i ring før den brenner opp kostnadstaket.
# Gjelder per agent: verksmesteren og hver nisse har hver sine runder.
MAX_ITERASJONER = int(os.environ.get("MAX_ITERASJONER", "10"))

# Verksmesteren er nivå 0, nissene nivå 1. Nisser som setter ut jobb til egne
# nisser er nivå 2. Dypere enn det blir det fort nisser som kaller hverandre i ring.
MAX_DYBDE = 2

# Holder rede på hvor dypt vi er og hvem som ga oppdraget, så nissene får
# riktig innrykk i loggen uten at hvert verktøy må sende det videre.
_dybde: ContextVar[int] = ContextVar("dybde", default=-1)
_forelder: ContextVar[str | None] = ContextVar("forelder", default=None)

# Tokenforbruket for hele kjøringen, alle agentene til sammen. Skrives ut når
# verksmesteren er ferdig, så dere ser hva flere nisser koster.
forbruk = {"kall": 0, "inn": 0, "ut": 0}
# Nissene kjører samtidig i hver sin tråd, så tellingen og utskriften må låses.
_forbruk_lås = threading.Lock()
_skrive_lås = threading.Lock()
# Juleskjermen tegner selv, så da skal ikke løkken skrive til konsollen.
STILLE = False

_klient = None


def hent_klient() -> anthropic.Anthropic:
    global _klient
    if not os.environ.get("ANTHROPIC_API_KEY"):
        raise RuntimeError("Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.")
    if _klient is None:
        _klient = anthropic.Anthropic()
    return _klient


@dataclass
class Svar:
    tekst: str
    stoppet: str | None  # None, "refusal", "max_tokens" eller "max_iterasjoner"
    runder: int


def kjør_agent(*, system, oppgave, verktøy=(), navn="agent", ikon="🤖") -> Svar:
    nivå = _dybde.get() + 1
    forelder = _forelder.get()
    if nivå == 0:
        ny_hendelsesfil()
    try:
        if nivå > MAX_DYBDE:
            raise RuntimeError(f"{navn} er for dypt nede (nivå {nivå}, maks {MAX_DYBDE}). La verksmesteren fordele jobben i stedet.")
        hendelse("start", agent=navn, ikon=ikon, niva=nivå, forelder=forelder, tekst=kutt(oppgave, 300))
        svar = _løkke(system, oppgave, verktøy, navn, ikon, nivå)
        if nivå == 0 and not STILLE:
            print(_grå(f"\n🎄 {forbruk['kall']} kall til modellen, {_tall(forbruk['inn'])} tokens inn, {_tall(forbruk['ut'])} ut"), flush=True)
            hendelse("ferdig", agent=navn, tekst=kutt(svar.tekst, 600), stoppet=svar.stoppet, **forbruk)
        else:
            hendelse("svar", agent=navn, til=forelder, tekst=kutt(svar.tekst, 300), stoppet=svar.stoppet)
        return svar
    except Exception as e:
        # Krasjet agenten, skal visningen likevel få vite at den er ferdig.
        if nivå == 0:
            hendelse("ferdig", agent=navn, tekst=kutt(e, 600), stoppet="feil", **forbruk)
        else:
            hendelse("svar", agent=navn, til=forelder, tekst=kutt(e, 300), stoppet="feil")
        raise


def _løkke(system, oppgave, verktøy, navn, ikon, nivå) -> Svar:
    logg = _lag_logg(navn, ikon, nivå)

    # Bare verktøy med en kjør-funksjon sendes til modellen. Stubbene blir med
    # av seg selv når dere implementerer dem.
    aktive = [v for v in verktøy if v["kjør"]]
    etter_navn = {v["definisjon"]["name"]: v for v in aktive}

    if nivå > 0:
        logg(f"📨 {_kort(oppgave, 500)}", _grå)
    messages = [{"role": "user", "content": oppgave}]
    siste_tekst = ""

    for runde in range(1, MAX_ITERASJONER + 1):
        svar = hent_klient().messages.create(
            model=MODELL,
            max_tokens=16000,
            output_config={"effort": "medium"},
            system=system,
            tools=[v["definisjon"] for v in aktive],
            messages=messages,
        )

        messages.append({"role": "assistant", "content": svar.content})
        bruk = svar.usage
        inn = bruk.input_tokens + (getattr(bruk, "cache_creation_input_tokens", None) or 0) + (getattr(bruk, "cache_read_input_tokens", None) or 0)
        with _forbruk_lås:
            forbruk["kall"] += 1
            forbruk["inn"] += inn
            forbruk["ut"] += bruk.output_tokens
        hendelse("tenker", agent=navn, runde=runde, inn=inn, ut=bruk.output_tokens)

        tekst = "\n".join(b.text for b in svar.content if b.type == "text").strip()
        if tekst:
            siste_tekst = tekst
            # Det verksmesteren svarer til slutt, vises i sin helhet. Alt annet er
            # mellomregning og vises dempet, så loggen er til å følge med på.
            ferdig = svar.stop_reason != "tool_use"
            if ferdig and nivå == 0:
                logg(tekst)
            else:
                logg(_kort(tekst, 600) if ferdig else tekst, _grå)

        if svar.stop_reason == "end_turn":
            return Svar(siste_tekst, None, runde)
        if svar.stop_reason == "refusal":
            detaljer = getattr(svar, "stop_details", None)
            logg(f"✖ Modellen avslo ({getattr(detaljer, 'category', None) or 'ukjent grunn'}).", _oransje)
            return Svar(siste_tekst, "refusal", runde)
        if svar.stop_reason == "max_tokens":
            logg("✖ Svaret ble kuttet (max_tokens).", _oransje)
            return Svar(siste_tekst, "max_tokens", runde)

        # Modellen kan be om flere verktøy samtidig. De kjøres samtidig, hver i sin
        # tråd, så nissene jobber parallelt. Alle resultatene må tilbake i én og
        # samme melding, i samme rekkefølge som kallene.
        kallene = [b for b in svar.content if b.type == "tool_use"]
        for kall in kallene:
            logg(_oransje(f"→ {kall.name}") + _grå(f" {_kort(json.dumps(kall.input, ensure_ascii=False), 200)}"))

        def kjør_ett(kall):
            _dybde.set(nivå)
            _forelder.set(navn)
            return _kjør_verktøy(etter_navn, kall, logg, navn)

        if len(kallene) == 1:
            resultater = [copy_context().run(kjør_ett, kallene[0])]
        else:
            with ThreadPoolExecutor(max_workers=len(kallene)) as utfører:
                # Hver tråd får sin egen kopi av konteksten, så dybde og forelder blir riktige.
                fremtider = [utfører.submit(copy_context().run, kjør_ett, kall) for kall in kallene]
                resultater = [f.result() for f in fremtider]
        messages.append({"role": "user", "content": resultater})

    logg(f"✖ Stoppet etter {MAX_ITERASJONER} runder (MAX_ITERASJONER).", _oransje)
    return Svar(siste_tekst, "max_iterasjoner", MAX_ITERASJONER)


def _kjør_verktøy(etter_navn, kall, logg, agent):
    """agent er den som kaller verktøyet. Er verktøyet en nisse, blir det et oppdrag
    i hendelsesfilen. Nissen skriver selv når den starter og svarer."""
    v = etter_navn.get(kall.name)

    def verktøy_hendelse(feil):
        inndata = json.dumps(kall.input, ensure_ascii=False, separators=(",", ":"))
        hendelse("verktoy", agent=agent, verktoy=kall.name, input=kutt(inndata, 200), feil=feil)

    if v is None:
        verktøy_hendelse(True)
        return _feil(kall, f"Ukjent verktøy «{kall.name}». Gyldige: {', '.join(etter_navn)}", logg)
    nisse = v.get("nisse")
    if nisse:
        oppdrag = kall.input.get("oppdrag") if isinstance(kall.input, dict) else None
        hendelse("oppdrag", agent=agent, til=nisse, verktoy=kall.name, tekst=kutt(oppdrag if isinstance(oppdrag, str) else "", 300))
    try:
        resultat = _kall(v["kjør"], kall.input)
        tekst = resultat if isinstance(resultat, str) else json.dumps(resultat, ensure_ascii=False, indent=2)
        if not nisse:
            verktøy_hendelse(False)
        logg(f"  ✓ {kall.name}: {len(tekst)} tegn tilbake", _grønn)
        return {"type": "tool_result", "tool_use_id": kall.id, "content": tekst}
    except Exception as e:  # Modellen får feilen tilbake og kan prøve på nytt.
        if not nisse:
            verktøy_hendelse(True)
        return _feil(kall, str(e), logg)


def _kall(funksjon, inndata):
    """Kaller verktøyet med input fra modellen. Argumenter funksjonen ikke kjenner,
    ignoreres, som i Node."""
    parametre = inspect.signature(funksjon).parameters
    if not any(p.kind is p.VAR_KEYWORD for p in parametre.values()):
        inndata = {k: v for k, v in inndata.items() if k in parametre}
    return funksjon(**inndata)


def _feil(kall, melding, logg):
    logg(f"  ✖ {kall.name}: {melding}", _oransje)
    return {"type": "tool_result", "tool_use_id": kall.id, "content": melding, "is_error": True}


# ── Logg ──
# Hver agent får sin farge og sitt innrykk, så overleveringene synes:
#   🎅 verksmesteren → spor_kalendernissen
#     📅 kalendernissen → les_kalender

_FARGER = [208, 39, 141, 70, 214, 45, 170, 118]


def _grå(t):
    return f"\x1b[90m{t}\x1b[0m"


def _oransje(t):
    return f"\x1b[38;5;208m{t}\x1b[0m"


def _grønn(t):
    return f"\x1b[32m{t}\x1b[0m"


def _lag_logg(navn, ikon, nivå):
    farge = _FARGER[sum(ord(t) for t in navn) % len(_FARGER)]
    merke = f"{'  ' * nivå}\x1b[38;5;{farge}m{ikon} {navn}\x1b[0m"

    def logg(tekst, stil=lambda t: t):
        # Hele meldingen skrives samlet, så linjene fra nisser som jobber samtidig
        # ikke blandes midt i en melding.
        if STILLE:
            return
        with _skrive_lås:
            for linje in tekst.split("\n"):
                print(f"{merke} {stil(linje)}", flush=True)

    return logg


def _tall(n):
    return f"{n:,}".replace(",", " ")


def _kort(tekst, maks):
    t = str(tekst or "")
    return f"{t[:maks]} … ({len(t)} tegn)" if len(t) > maks else t
