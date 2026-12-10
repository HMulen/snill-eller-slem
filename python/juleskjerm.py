"""Juleskjermen: se verkstedet jobbe, live i terminalen.

  python juleskjerm.py          PR #212
  python juleskjerm.py 214      en annen PR

Verksmesteren og nissene får hvert sitt kort, oppdragene og svarene ruller
forbi nederst, og til slutt kommer dommen: snill, slem eller sjekkes to ganger.
Finnes det fasit for PR-en, vises målingen også.
"""

import random
import sys
import threading
import time
from collections import deque
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")
sys.stderr.reconfigure(encoding="utf-8")

from rich import box
from rich.align import Align
from rich.console import Console, Group
from rich.layout import Layout
from rich.live import Live
from rich.markdown import Markdown
from rich.panel import Panel
from rich.spinner import Spinner
from rich.table import Table
from rich.text import Text

import agent
import hendelser
import verksted
from maal import FASIT, finn_dom, mål

LOGG = Path(__file__).resolve().parent.parent / "logg"

RØD = "#e63946"
GRØNN = "#2a9d8f"
GULL = "#f4c95d"
SNØ = "#f1faee"
GRAN = "#1b7a3d"

VERKTØY_IKON = {
    "les_pr": "📜",
    "les_diff": "🧾",
    "les_fil": "📖",
    "finn_bruk": "🧭",
    "les_retningslinjer": "📏",
}

DOMMER = {
    "snill": ("🎁", "S N I L L", GRØNN, "Kan godkjennes. Gaven er pakket."),
    "slem": ("🪨", "S L E M", RØD, "Kull i strømpen. Må fikses først."),
    "sjekkes to ganger": ("📜", "S J E K K E S   T O   G A N G E R", GULL, "Et menneske må se på listen."),
}


# ── Hvem som er i verkstedet ──

def finn_nissene():
    """Verksmesteren først, så nissene i den rekkefølgen den har dem som verktøy."""
    oppsett = {v["navn"]: v for v in vars(verksted).values() if isinstance(v, dict) and "navn" in v and "system" in v}
    rekkefølge = [verksted.verksmester["navn"]] + [
        v["nisse"] for v in verksted.verksmester["verktøy"] if v.get("nisse") and v.get("kjør")
    ]
    return [(navn, oppsett[navn].get("ikon", "🧝")) for navn in rekkefølge if navn in oppsett]


class Verkstedet:
    """Tilstanden skjermen tegner. Oppdateres fra hendelsene, som kan komme fra flere tråder."""

    def __init__(self, pr):
        self.pr = pr
        self.lås = threading.Lock()
        self.start = time.monotonic()
        self.nisser = {}
        for navn, ikon in finn_nissene():
            self.nisser[navn] = {
                "ikon": ikon, "status": "venter", "aktivitet": "sover i høyet",
                "runder": 0, "inn": 0, "ut": 0, "verktøy": 0,
            }
        self.ikoner = {navn: n["ikon"] for navn, n in self.nisser.items()}
        self.strøm = deque(maxlen=9)
        self.kall = 0
        self.inn = 0
        self.ut = 0
        self.ferdig = False
        self.svar = None
        self.feil = None

    def nisse(self, navn):
        return self.nisser.setdefault(navn, {
            "ikon": "🧝", "status": "venter", "aktivitet": "", "runder": 0, "inn": 0, "ut": 0, "verktøy": 0,
        })

    def ikon(self, navn):
        return self.ikoner.get(navn, "🧝")

    def logg(self, tekst):
        sekunder = time.monotonic() - self.start
        self.strøm.append((f"{int(sekunder // 60):02d}:{int(sekunder % 60):02d}", tekst))

    def hendelse(self, h):
        with self.lås:
            type_ = h["type"]
            navn = h.get("agent", "")
            n = self.nisse(navn) if navn else None
            if type_ == "start":
                n["status"] = "jobber"
                n["aktivitet"] = "pakker opp oppdraget"
            elif type_ == "tenker":
                n["runder"] = h.get("runde", 0)
                n["inn"] += h.get("inn", 0)
                n["ut"] += h.get("ut", 0)
                n["aktivitet"] = f"💭 tenker, runde {h.get('runde', '?')}"
                self.kall += 1
                self.inn += h.get("inn", 0)
                self.ut += h.get("ut", 0)
            elif type_ == "verktoy":
                verktøy = h.get("verktoy", "")
                ikon = VERKTØY_IKON.get(verktøy, "🔧")
                hva = _kort_input(h.get("input", ""))
                n["verktøy"] += 1
                n["aktivitet"] = f"{ikon} {verktøy} {hva}".strip()
                merke = f"[{RØD}]✖[/]" if h.get("feil") else ikon
                self.logg(f"{self.ikon(navn)} {merke} [dim]{navn}[/] {verktøy} [dim]{hva}[/]")
            elif type_ == "oppdrag":
                til = h.get("til", "")
                n["aktivitet"] = f"🎁 gir oppdrag til {til}"
                self.nisse(til)["status"] = "jobber"
                self.nisse(til)["aktivitet"] = "📨 har fått et oppdrag"
                self.logg(f"{self.ikon(navn)} [bold {GULL}]──🎁──▶[/] {self.ikon(til)} [bold]{til}[/] [dim]{_kort(h.get('tekst', ''), 70)}[/]")
            elif type_ == "svar":
                til = h.get("til", "")
                stoppet = h.get("stoppet")
                n["status"] = "feil" if stoppet == "feil" else "ferdig"
                n["aktivitet"] = "📬 leverte svaret" if not stoppet else f"⚠ stoppet: {stoppet}"
                self.logg(f"{self.ikon(navn)} [bold {GRØNN}]──📬──▶[/] {self.ikon(til)} [bold]{til}[/] [dim]{_kort(h.get('tekst', ''), 70)}[/]")
                if til in self.nisser:
                    self.nisser[til]["aktivitet"] = f"📥 leser svaret fra {navn}"
            elif type_ == "ferdig":
                n["status"] = "feil" if h.get("stoppet") == "feil" else "ferdig"
                n["aktivitet"] = "✍ anmeldelsen er skrevet"
                self.logg(f"{self.ikon(navn)} [bold {GULL}]⭐ anmeldelsen er ferdig[/]")


def _kort(tekst, maks):
    t = " ".join(str(tekst or "").split())
    return t if len(t) <= maks else t[: maks - 1] + "…"


def _kort_input(inndata):
    """Viser det viktigste fra verktøyets input: filen, navnet eller PR-en."""
    import json

    try:
        d = json.loads(inndata)
    except Exception:
        return _kort(inndata, 40)
    if not isinstance(d, dict):
        return ""
    for nøkkel in ("fil", "navn", "seksjon"):
        if d.get(nøkkel):
            return _kort(d[nøkkel], 40)
    return f"#{d['pr']}" if "pr" in d else ""


# ── Tegningen ──

class Snø:
    """Snøfnugg som faller over toppen av skjermen."""

    TEGN = ["❄", "❅", "❆", "·", "*", "•"]

    def __init__(self, høyde=3):
        self.høyde = høyde
        self.fnugg = []

    def tegn(self, bredde):
        if random.random() < 0.9:
            for _ in range(max(1, bredde // 25)):
                self.fnugg.append([random.randrange(bredde), 0, random.choice(self.TEGN), random.choice([0.35, 0.5, 0.8])])
        for f in self.fnugg:
            f[1] += f[3]
            f[0] = (f[0] + random.choice([-1, 0, 0, 1])) % bredde
        self.fnugg = [f for f in self.fnugg if f[1] < self.høyde]
        rader = [[" "] * bredde for _ in range(self.høyde)]
        for x, y, t, _ in self.fnugg:
            rader[int(y)][x] = t
        return Text("\n".join("".join(r) for r in rader), style=SNØ)


def juletre(ramme):
    lys = [RØD, GULL, "#4ea8de", "#ff99c8", SNØ]
    linjer = ["    ★    ", "   /o\\   ", "  /o o\\  ", " /o o o\\ ", "/o o o o\\", "   |_|   "]
    tekst = Text()
    for i, linje in enumerate(linjer):
        for j, tegn in enumerate(linje):
            if tegn == "★":
                tekst.append(tegn, style=f"bold {GULL}" if ramme % 4 < 2 else f"{GULL}")
            elif tegn == "o":
                tekst.append("●", style=lys[(i * 7 + j * 3 + ramme // 2) % len(lys)])
            elif tegn in "/\\":
                tekst.append(tegn, style=GRAN)
            elif tegn in "|_":
                tekst.append(tegn, style="#8b5a2b")
            else:
                tekst.append(tegn)
        tekst.append("\n")
    return tekst


def topp(v, ramme, snø, bredde):
    tittel = Text(justify="center")
    tittel.append("🎄  N I S S E V E R K S T E D E T  🎄\n", style=f"bold {RØD}")
    tittel.append("Snill eller slem · kodegjennomgang som sjekker listen to ganger\n\n", style=f"italic {SNØ}")
    tittel.append(f"Pull request #{v.pr}", style=f"bold {GULL}")
    rad = Table.grid(expand=True)
    rad.add_column(width=11)
    rad.add_column(ratio=1)
    rad.add_column(width=11)
    rad.add_row(juletre(ramme), Align.center(tittel, vertical="middle"), juletre(ramme + 3))
    return Group(snø.tegn(bredde), rad)


STATUS = {
    "venter": ("💤", "dim", "venter"),
    "jobber": (None, f"bold {GULL}", "jobber"),
    "ferdig": ("✅", f"bold {GRØNN}", "ferdig"),
    "feil": ("❌", f"bold {RØD}", "feil"),
}


def kort(navn, n, hoved=False):
    ikon, stil, ord_ = STATUS[n["status"]]
    status = Spinner("christmas", text=Text(ord_, style=stil)) if n["status"] == "jobber" else Text(f"{ikon} {ord_}", style=stil)
    tall = f"💭 {n['runder']}  🔧 {n['verktøy']}  🪙 {_tokens(n['inn'] + n['ut'])}"
    innhold = Group(
        Text(f"{n['ikon']} {navn}", style="bold", no_wrap=True, overflow="ellipsis"),
        status,
        Text(_kort(n["aktivitet"], 60 if hoved else 28), style=SNØ if n["status"] == "jobber" else "dim", no_wrap=True, overflow="ellipsis"),
        Text(tall, style="dim", no_wrap=True, overflow="ellipsis"),
    )
    farge = {"venter": "grey37", "jobber": GULL, "ferdig": GRØNN, "feil": RØD}[n["status"]]
    return Panel(innhold, border_style=farge, box=box.ROUNDED, padding=(0, 1))


def gulvet(v):
    navnene = list(v.nisser)
    mester, nisser = navnene[0], navnene[1:]
    rad = Table.grid(expand=True, padding=(0, 1))
    for _ in nisser:
        rad.add_column(ratio=1)
    rad.add_row(*(Text(_pil(v.nisser[navn]["status"]), style=GULL, justify="center") for navn in nisser))
    rad.add_row(*(kort(navn, v.nisser[navn]) for navn in nisser))
    return Group(Align.center(kort(mester, v.nisser[mester], hoved=True), width=60), rad)


def _pil(status):
    """Hva som går mellom verksmesteren og nissen akkurat nå."""
    return {"venter": "│", "jobber": "🎁 ↓", "ferdig": "📬 ↑", "feil": "✖"}[status]


def _tokens(n):
    return f"{n / 1000:.1f}k" if n >= 1000 else str(n)


def strømmen(v):
    tabell = Table.grid(padding=(0, 1))
    tabell.add_column(style="dim", width=5)
    tabell.add_column(ratio=1, no_wrap=True, overflow="ellipsis")
    for tid, tekst in v.strøm:
        tabell.add_row(tid, Text.from_markup(tekst))
    return Panel(tabell, title=f"[bold {GULL}]📯 Oppslagstavla[/]", title_align="left", border_style=GRAN, box=box.ROUNDED)


def bunn(v):
    sekunder = time.monotonic() - v.start
    ferdige = sum(1 for n in v.nisser.values() if n["status"] == "ferdig")
    bånd = "".join("🎁" if i < ferdige else "▫" for i in range(len(v.nisser)))
    t = Text(justify="center")
    t.append(f"⏱ {int(sekunder // 60)}:{int(sekunder % 60):02d}   ", style=SNØ)
    t.append(f"🧠 {v.kall} kall   ", style=SNØ)
    t.append(f"📥 {v.inn:,} inn   📤 {v.ut:,} ut   ".replace(",", " "), style=SNØ)
    t.append(f"{bånd}", style=GULL)
    return t


def skjerm(v, ramme, snø, bredde):
    with v.lås:
        layout = Layout()
        layout.split_column(
            Layout(topp(v, ramme, snø, bredde), name="topp", size=9),
            Layout(gulvet(v), name="gulv", size=14),
            Layout(strømmen(v), name="strøm", size=11),
            Layout(bunn(v), name="bunn", size=1),
        )
        return layout


def dom_banner(dom):
    ikon, ord_, farge, undertekst = DOMMER.get(dom, ("❔", "U K J E N T", "grey50", "Fant ingen dom i anmeldelsen."))
    t = Text(justify="center")
    t.append(f"\n{ikon}   {ord_}   {ikon}\n", style=f"bold {farge}")
    t.append(f"{undertekst}\n", style=f"italic {SNØ}")
    return Panel(t, title=f"[bold {GULL}]⭐ Dommen fra verksmesteren ⭐[/]", border_style=farge, box=box.DOUBLE)


def målingen(pr, tekst):
    if pr not in FASIT:
        return None
    r = mål(pr, tekst)
    antall = len(FASIT[pr]["feller"])
    t = Text()
    t.append("Dom  ", style="bold")
    t.append("✓ riktig\n" if r["riktig_dom"] else f"✖ ventet {FASIT[pr]['dom']}\n", style=GRØNN if r["riktig_dom"] else RØD)
    t.append("Feller  ", style="bold")
    t.append("🎄" * len(r["funnet"]) + "▫" * len(r["mangler"]), style=GULL)
    t.append(f"  {len(r['funnet'])}/{antall}\n")
    t.append("Falske alarmer  ", style="bold")
    t.append(f"{len(r['falske'])}\n", style=GRØNN if not r["falske"] else RØD)
    for navn in r["mangler"]:
        t.append(f"  mangler: {navn}\n", style="dim")
    for navn in r["falske"]:
        t.append(f"  falsk alarm: {navn}\n", style=RØD)
    return Panel(t, title=f"[bold {GULL}]📏 Målt mot fasit.md[/]", border_style=GRAN, box=box.ROUNDED)


# ── Kjøringen ──

def main(argv):
    pr = (argv[0] if argv else "212").lstrip("#")
    konsoll = Console()
    v = Verkstedet(pr)
    hendelser.lyttere.append(v.hendelse)
    agent.STILLE = True

    def kjør():
        try:
            v.svar = agent.kjør_agent(**verksted.verksmester, oppgave=f"PR #{pr} har kommet inn. Er den snill eller slem?")
        except Exception as e:  # Vises på skjermen i stedet for å drepe den.
            v.feil = e
        finally:
            v.ferdig = True

    tråd = threading.Thread(target=kjør, daemon=True)
    snø = Snø()
    ramme = 0
    try:
        with Live(console=konsoll, screen=True, refresh_per_second=10) as live:
            tråd.start()
            while not v.ferdig:
                live.update(skjerm(v, ramme, snø, konsoll.size.width))
                ramme += 1
                time.sleep(0.12)
            # Et lite øyeblikk med alle kortene ferdige før dommen.
            for _ in range(10):
                live.update(skjerm(v, ramme, snø, konsoll.size.width))
                ramme += 1
                time.sleep(0.12)
    except KeyboardInterrupt:
        konsoll.print(f"[{RØD}]Verkstedet ble stengt før det var ferdig.[/]")
        return

    if v.feil:
        konsoll.print(Panel(f"{v.feil}", title="❌ Verkstedet krasjet", border_style=RØD))
        sys.exit(1)

    tekst = v.svar.tekst
    LOGG.mkdir(exist_ok=True)
    (LOGG / f"anmeldelse-{pr}.md").write_text(tekst, encoding="utf-8")

    konsoll.print(Panel(Markdown(tekst), title=f"[bold {GULL}]🎅 Anmeldelsen av PR #{pr}[/]", border_style=GRAN, box=box.ROUNDED))
    konsoll.print(dom_banner(finn_dom(tekst)))
    måling = målingen(pr, tekst)
    if måling:
        konsoll.print(måling)
    sekunder = time.monotonic() - v.start
    konsoll.print(Align.center(Text(
        f"🎄 {v.kall} kall · {v.inn:,} tokens inn · {v.ut:,} ut · {int(sekunder // 60)} min {int(sekunder % 60)} s · God jul! 🎄".replace(",", " "),
        style=f"italic {SNØ}",
    )))


if __name__ == "__main__":
    main(sys.argv[1:])
