# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A hackathon starter ("Snill eller slem", Norwegian) for building a multi-agent code-review workshop. A **verksmester** (orchestrator agent) reads a pull request and delegates to specialist **nisser** (sub-agents), then merges their findings into one review with a verdict: *snill* (approve), *slem* (must fix), or *sjekkes to ganger* (human check). The task text lives on the event's info page; the README is in Norwegian. Prompts, comments and output are in Norwegian — keep new ones in Norwegian.

The same workshop is implemented in five languages with identical names and structure: `node/`, `python/`, `java/`, `kotlin/`, `go/`. A change to behavior (prompts, tools, agent loop) usually needs mirroring in each language the user cares about; teams typically pick one.

## Commands

Setup: `cp .env.example .env` and set `ANTHROPIC_API_KEY` (optional: `MODELL`, `MAX_ITERASJONER`, `VERKSTED_LOGG=0`). `.env` is at the repo root and is gitignored.

| Language | Verify key/model | Run | Run on a given PR |
|---|---|---|---|
| node (>=20.12) | `npm run sjekk` | `npm start` | `npm start -- "PR #213 ..."` |
| python (>=3.10) | `python -m sjekk` | `python main.py` | `python main.py "PR #213 ..."` |
| java / kotlin (JDK 21) | `./gradlew sjekk` | `./gradlew run` | `./gradlew run --args="PR #213 ..."` |
| go (>=1.24) | `go run ./sjekk` | `go run .` | `go run . "PR #213 ..."` |

Run from inside the language directory (`gradlew.bat` on Windows). `npm install` / `pip install -r requirements.txt` first. There is no test suite or linter for the workshop code itself.

Live view (Python only): `python juleskjerm.py` opens an arrow-key menu (`questionary`) of every PR in `data/pr/`, plus "Kjør alle" (ends in a scoreboard) and "Avslutt"; it loops until Avslutt. Each run is a full-screen `rich` UI fed by `hendelser.lyttere`, with `agent.STILLE` silencing the normal console log. Ctrl+C aborts only the current run; its thread keeps running in the background, and the `KJØRING` ContextVar (inherited by nisse threads via `copy_context`) keeps its events off later screens.

Quality measurement (Python only): `python maal.py [212 213 214]` runs the workshop and grades verdicts, traps found and false alarms against `fasit.md` (regex-based; checks that a trap is mentioned, not how it's rated). `python maal.py --fra ../logg` re-grades the saved reviews in `logg/anmeldelse-<pr>.md` without API calls. Update both `fasit.md` and `FASIT` in `maal.py` together.

## Architecture

- **Verksted (`verksted.js` / `verksted.py` / `Verksted.java|kt` / `verksted.go`)** — the file teams edit. Defines each nisse (`navn`, `ikon`, `system` prompt, `verktøy`) and the `verksmester` whose tools are `lesPr` plus one `nisse(...)` tool per specialist. A nisse with `system: null` is a **stub** and is not sent to the model (same for tools with `kjør: null`). `lesbarhetsnissen` ships as a stub with a TODO; `sikkerhetsnissen` is the reference pattern.
- **Nisse wrapper (`nisse.*`)** — turns a sub-agent into an ordinary tool for the orchestrator: takes an `oppdrag` string, runs its own agent loop, returns text. Sub-agents see nothing of the orchestrator's context, so the `oppdrag` must carry the PR number, what it does, which files, and the desired output. Incomplete runs are flagged to the orchestrator via `svar.stoppet`.
- **Agent loop (`agent.*`)** — generic tool-use loop with the Anthropic SDK, capped by `MAX_ITERASJONER` (default 10). Shared by orchestrator and nisser. `sjekk` is a one-call smoke test of key/model/base URL (`ANTHROPIC_BASE_URL` honored).
- **Tools (`verktoy.*` / `Verktoyene.*`)** — read-only tools over `data/`: PR description, diff, guidelines, repo files. The diff is pre-processed so each line is prefixed with its post-change line number (`+  16 | ...`), letting agents cite file:line without counting.
- **Event log (`hendelser.*`)** — each run writes JS-callback lines to `logg/verksted.js` (types: `start`, `tenker`, `verktoy`, `oppdrag`, `svar`, `ferdig`) for an external workshop visualization. Gitignored; disable with `VERKSTED_LOGG=0`.

## Data (`data/`)

- `pr/212|213|214/` — `beskrivelse.md` + `endring.diff` per PR. #212 is the default/example; #213 and #214 test generalization (not all are bad). Tools default to #212 when no number is given.
- `repo/` — an invented Node codebase ("Ønskelisten") representing the code *before* the PRs; all PRs diff against it.
- `retningslinjer.md` — department guidelines with a **date per section**; findings should cite section and date (dates may matter for which rules apply).

When adding tools or nisser, keep names identical across languages; tool names sent to the model are ASCII (e.g. `spor_sikkerhetsnissen`).
