// Verktøyene nissene i kodegjennomgangen har. Et verktøy er en definisjon (det
// modellen ser) og en kjør-funksjon (det som faktisk skjer).
// Kjor == nil betyr stub, og da sendes verktøyet ikke til modellen.
package main

import (
	"context"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"unicode"

	"nisseverksted/agent"
)

var data = filepath.Join(agent.Rot, "data")

// Kodeprosjektet slik det var før pull requesten. les_fil og finn_bruk leser herfra.
var repo = filepath.Join(data, "repo")

func lesTekst(deler ...string) (string, error) {
	b, err := os.ReadFile(filepath.Join(append([]string{data}, deler...)...))
	if err != nil {
		return "", err
	}
	return string(b), nil
}

// Hver pull request ligger i data/pr/<nummer>/. Uten nummer gjelder det #212.
const standardPr = "212"

var bareTall = regexp.MustCompile(`^\d+$`)

func finnPr(inn agent.Inndata) (string, error) {
	pr := inn.Tekst("pr")
	if pr == "" {
		return standardPr, nil
	}
	mapper, err := os.ReadDir(filepath.Join(data, "pr"))
	if err != nil {
		return "", err
	}
	var alle []string
	for _, m := range mapper {
		if bareTall.MatchString(m.Name()) {
			alle = append(alle, m.Name())
		}
	}
	sort.Slice(alle, func(i, j int) bool {
		a, _ := strconv.Atoi(alle[i])
		b, _ := strconv.Atoi(alle[j])
		return a < b
	})
	s := strings.TrimPrefix(strings.TrimSpace(pr), "#")
	for _, n := range alle {
		if n == s {
			return s, nil
		}
	}
	nr := make([]string, len(alle))
	for i, n := range alle {
		nr[i] = "#" + n
	}
	return "", fmt.Errorf("Fant ikke PR «%s». Pull requestene er: %s", pr, strings.Join(nr, ", "))
}

// diffFil er én fil i diffen.
type diffFil struct {
	fil     string
	status  string
	lagtTil int
	fjernet int
	linjer  []string
	iHunk   bool
}

var hunk = regexp.MustCompile(`^@@ -\d+(?:,\d+)? \+(\d+)(?:,\d+)? @@`)

// Deler diffen opp per fil og setter linjenummeret i filen etter endringen foran
// hver linje, så nissene kan oppgi funn med fil og linje uten å regne selv.
//
//   - 16 | const d = ...     lagt til, linje 16 etter endringen
//   - | const x = ...     fjernet, finnes ikke etter endringen
//     17 | ...               uendret
func lesDiffen(nr string) ([]*diffFil, error) {
	tekst, err := lesTekst("pr", nr, "endring.diff")
	if err != nil {
		return nil, err
	}
	tekst = strings.TrimSuffix(tekst, "\n")
	vis := func(merke, nr, resten string) string {
		if resten != "" {
			return merke + nr + " | " + resten
		}
		return merke + nr + " |"
	}
	var filer []*diffFil
	var fil *diffFil
	ny := 0
	for _, linje := range strings.Split(tekst, "\n") {
		if strings.HasPrefix(linje, "diff --git ") {
			navn := linje[strings.LastIndex(linje, " b/")+3:]
			fil = &diffFil{fil: navn, status: "endret", linjer: []string{linje}}
			filer = append(filer, fil)
			continue
		}
		if fil == nil {
			continue
		}
		if hode := hunk.FindStringSubmatch(linje); hode != nil {
			ny, _ = strconv.Atoi(hode[1])
			fil.iHunk = true
			fil.linjer = append(fil.linjer, linje)
			continue
		}
		if !fil.iHunk {
			if strings.HasPrefix(linje, "new file mode") {
				fil.status = "ny"
			}
			if strings.HasPrefix(linje, "deleted file mode") {
				fil.status = "slettet"
			}
			fil.linjer = append(fil.linjer, linje)
			continue
		}
		tegn, resten := "", ""
		if linje != "" {
			tegn, resten = linje[:1], linje[1:]
		}
		switch tegn {
		case "+":
			fil.lagtTil++
			fil.linjer = append(fil.linjer, vis("+", fmt.Sprintf("%4d", ny), resten))
			ny++
		case "-":
			fil.fjernet++
			fil.linjer = append(fil.linjer, vis("-", "    ", resten))
		case " ", "":
			fil.linjer = append(fil.linjer, vis(" ", fmt.Sprintf("%4d", ny), resten))
			ny++
		default:
			fil.linjer = append(fil.linjer, linje) // «\ No newline at end of file»
		}
	}
	return filer, nil
}

func filnavn(filer []*diffFil) string {
	navn := make([]string, len(filer))
	for i, f := range filer {
		navn[i] = f.fil
	}
	return strings.Join(navn, ", ")
}

// Godtar hele stien (src/ruter/onsker.js) eller slutten av den (onsker.js).
func finnDiffFil(filer []*diffFil, søk string) (*diffFil, error) {
	s := strings.TrimPrefix(strings.TrimSpace(søk), "./")
	var treff []*diffFil
	for _, f := range filer {
		if f.fil == s {
			treff = append(treff, f)
		}
	}
	if len(treff) == 0 {
		for _, f := range filer {
			if strings.HasSuffix(f.fil, "/"+s) {
				treff = append(treff, f)
			}
		}
	}
	switch len(treff) {
	case 1:
		return treff[0], nil
	case 0:
		return nil, fmt.Errorf("Filen «%s» er ikke endret i pull requesten. Endrede filer: %s", søk, filnavn(filer))
	}
	return nil, fmt.Errorf("«%s» matcher flere filer: %s. Bruk hele stien.", søk, filnavn(treff))
}

var lesPr = agent.Verktoy{
	Navn: "les_pr",
	Beskrivelse: "Leser en pull request: tittel, forfatter og beskrivelsen av hva den gjør, pluss listen over endrede filer " +
		"(status ny eller endret, og antall linjer lagt til og fjernet). Beskrivelsen er det forfatteren sier, ikke nødvendigvis det koden gjør. Uten pr: #212. Et nummer som ikke finnes, gir listen over pull requestene.",
	Skjema: `{
  "type": "object",
  "properties": {
    "pr": { "type": "number", "description": "Nummeret på pull requesten, f.eks. 213. Utelat for #212." }
  }
}`,
	Kjor: func(ctx context.Context, inn agent.Inndata) (any, error) {
		nr, err := finnPr(inn)
		if err != nil {
			return nil, err
		}
		beskrivelse, err := lesTekst("pr", nr, "beskrivelse.md")
		if err != nil {
			return nil, err
		}
		filer, err := lesDiffen(nr)
		if err != nil {
			return nil, err
		}
		liste := []*agent.Obj{}
		for _, f := range filer {
			liste = append(liste, agent.NyObj("fil", f.fil, "status", f.status, "lagt_til", f.lagtTil, "fjernet", f.fjernet))
		}
		return agent.NyObj("beskrivelse", beskrivelse, "filer", liste), nil
	},
}

var lesDiff = agent.Verktoy{
	Navn: "les_diff",
	Beskrivelse: "Leser endringene i en pull request som unified diff. Uten fil: hele diffen. Med fil (hele stien eller filnavnet): bare den filen. " +
		"Foran hver linje står linjenummeret i filen etter endringen, så funn kan oppgis med fil og linje. " +
		"Linjer med + er lagt til, linjer med - er fjernet og har ikke nummer. Diffen viser bare de endrede linjene og noen linjer rundt. Uten pr: #212.",
	Skjema: `{
  "type": "object",
  "properties": {
    "fil": { "type": "string", "description": "Filen du vil se, f.eks. src/app.js eller app.js. Utelat for hele diffen." },
    "pr": { "type": "number", "description": "Nummeret på pull requesten, f.eks. 213. Utelat for #212." }
  }
}`,
	Kjor: func(ctx context.Context, inn agent.Inndata) (any, error) {
		nr, err := finnPr(inn)
		if err != nil {
			return nil, err
		}
		filer, err := lesDiffen(nr)
		if err != nil {
			return nil, err
		}
		if fil := inn.Tekst("fil"); fil != "" {
			f, err := finnDiffFil(filer, fil)
			if err != nil {
				return nil, err
			}
			return strings.Join(f.linjer, "\n"), nil
		}
		deler := make([]string, len(filer))
		for i, f := range filer {
			deler[i] = strings.Join(f.linjer, "\n")
		}
		return strings.Join(deler, "\n"), nil
	},
}

type seksjon struct{ tittel, tekst string }

func trimSlutt(s string) string { return strings.TrimRightFunc(s, unicode.IsSpace) }

// Deler retningslinjene ved hver linje som starter med «## ».
func lesSeksjoner() (string, []seksjon, error) {
	tekst, err := lesTekst("retningslinjer.md")
	if err != nil {
		return "", nil, err
	}
	deler := strings.Split(tekst, "\n## ")
	var seksjoner []seksjon
	for _, d := range deler[1:] {
		d = "## " + d
		seksjoner = append(seksjoner, seksjon{tittel: strings.SplitN(d, "\n", 2)[0][3:], tekst: trimSlutt(d)})
	}
	return deler[0], seksjoner, nil
}

func titler(liste []seksjon) string {
	t := make([]string, len(liste))
	for i, s := range liste {
		t[i] = s.tittel
	}
	return strings.Join(t, "; ")
}

var seksjonsnummer = regexp.MustCompile(`^\d+\.?$`)

var lesRetningslinjer = agent.Verktoy{
	Navn: "les_retningslinjer",
	Beskrivelse: "Leser avdelingens retningslinjer for kode. Hver seksjon har en dato for når den sist ble oppdatert. " +
		"Uten seksjon: hele dokumentet. Med seksjon (nummer eller en del av navnet, f.eks. 1 eller sikkerhet): bare den seksjonen.",
	Skjema: `{
  "type": "object",
  "properties": {
    "seksjon": { "type": "string", "description": "Nummer (1) eller navn (sikkerhet). Utelat for hele dokumentet." }
  }
}`,
	Kjor: func(ctx context.Context, inn agent.Inndata) (any, error) {
		innledning, seksjoner, err := lesSeksjoner()
		if err != nil {
			return nil, err
		}
		valgt := inn.Tekst("seksjon")
		if valgt == "" {
			alt := []string{trimSlutt(innledning)}
			for _, s := range seksjoner {
				alt = append(alt, s.tekst)
			}
			return strings.Join(alt, "\n\n"), nil
		}
		s := strings.ToLower(strings.TrimSpace(valgt))
		var treff []seksjon
		for _, x := range seksjoner {
			if seksjonsnummer.MatchString(s) {
				if strings.HasPrefix(x.tittel, strings.Replace(s, ".", "", 1)+".") {
					treff = append(treff, x)
				}
			} else if strings.Contains(strings.ToLower(x.tittel), s) {
				treff = append(treff, x)
			}
		}
		switch len(treff) {
		case 1:
			return treff[0].tekst, nil
		case 0:
			return nil, fmt.Errorf("Fant ingen seksjon som matcher «%s». Seksjonene er: %s", valgt, titler(seksjoner))
		}
		return nil, fmt.Errorf("«%s» matcher flere seksjoner: %s. Bruk nummeret.", valgt, titler(treff))
	},
}

var lesFil = agent.Verktoy{
	Navn: "les_fil",
	Beskrivelse: "Leser en hel fil fra kodeprosjektet slik den var før pull requesten, med linjenummer foran hver linje. " +
		"Bruk den for å se sammenhengen rundt en endring: det som står over og under, og resten av filen. " +
		"Linjenumrene gjelder filen før endringen og kan avvike fra diffen. Filer som er nye i pull requesten, finnes ikke her.",
	Skjema: `{
  "type": "object",
  "properties": {
    "fil": { "type": "string", "description": "Stien i prosjektet, f.eks. src/app.js." }
  },
  "required": ["fil"]
}`,
	// TODO: Les filen fra data/repo/ (repo over) og returner den med linjenummer
	// foran hver linje, på samme form som les_diff («  12 | kode»). Stien kommer
	// fra modellen, så sørg for at den ikke kan peke ut av data/repo/ (../ eller
	// absolutt sti). Finnes ikke filen, returner en error (fmt.Errorf) som lister
	// filene som finnes.
	Kjor: nil,
}

var finnBruk = agent.Verktoy{
	Navn: "finn_bruk",
	Beskrivelse: "Søker etter et navn (funksjon, variabel, tabell, rute) i hele kodeprosjektet slik det var før pull requesten. " +
		"Gir fil, linje og selve linjen for hvert treff. Nyttig for å se hvordan noe brukes andre steder, eller om det brukes i det hele tatt.",
	Skjema: `{
  "type": "object",
  "properties": {
    "navn": { "type": "string", "description": "Teksten det søkes etter, f.eks. validerOnske." }
  },
  "required": ["navn"]
}`,
	// TODO: Gå gjennom alle filene under data/repo/ (også undermapper) og returner
	// hver linje som inneholder navn, som agent.NyObj("fil", ..., "linje", ..., "tekst", ...),
	// der fil er stien relativt til data/repo/. Ingen treff er et svar, ikke en feil.
	Kjor: nil,
}
