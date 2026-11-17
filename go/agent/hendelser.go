package agent

import (
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// Hendelsesfilen. Alt agentene gjør, skrives også som én linje per hendelse til
// logg/verksted.js i roten av repoet:
//
//	verksted({"n":1,"ms":0,"type":"start","agent":"verksmesteren",...});
//
// verkstedet.html leser filen hvert sekund og viser verkstedet mens det jobber:
// hvem som jobber, oppdrag som går mellom nissene, og tokens. Filen startes på
// nytt hver gang verksmesteren starter. VERKSTED_LOGG=0 i .env slår det av.
// Skrivingen skal aldri stoppe agenten, så feil her ignoreres.

var hendelser = struct {
	sync.Mutex
	n     int
	start time.Time
}{start: time.Now()}

func hendelsesfil() string { return filepath.Join(Rot, "logg", "verksted.js") }

func hendelserAv() bool { return strings.TrimSpace(Miljo("VERKSTED_LOGG")) == "0" }

// nyHendelsesfil: når verksmesteren starter, tom fil, løpenummer og klokke fra null.
func nyHendelsesfil() {
	hendelser.Lock()
	defer hendelser.Unlock()
	hendelser.n = 0
	hendelser.start = time.Now()
	if hendelserAv() {
		return
	}
	// Ingen fil, ingen visning. Agenten kjører som før.
	_ = os.MkdirAll(filepath.Dir(hendelsesfil()), 0o755)
	_ = os.WriteFile(hendelsesfil(), nil, 0o644)
}

// hendelse skriver feltene i den rekkefølgen de står, likt i alle fem språk:
// hendelse("svar", "agent", navn, ...).
func hendelse(type_ string, felt ...any) {
	if hendelserAv() {
		return
	}
	hendelser.Lock()
	defer hendelser.Unlock()
	defer func() { _ = recover() }() // Som over.
	hendelser.n++
	linje := NyObj("n", hendelser.n, "ms", int(time.Since(hendelser.start).Milliseconds()), "type", type_)
	for i := 0; i+1 < len(felt); i += 2 {
		linje.Sett(felt[i].(string), felt[i+1])
	}
	f, err := os.OpenFile(hendelsesfil(), os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644)
	if err != nil {
		return
	}
	defer f.Close()
	_, _ = f.WriteString("verksted(" + Kompakt(linje) + ");\n")
}

// kutt kutter til høyst maks tegn (kodepunkter, så alle språkene teller likt).
func kutt(tekst string, maks int) string {
	tegn := []rune(tekst)
	if len(tegn) <= maks {
		return tekst
	}
	return string(tegn[:maks-1]) + "…"
}

// tekstEllerNull gir nil for tom tekst, så den blir null i JSON som i de andre språkene.
func tekstEllerNull(s string) any {
	if s == "" {
		return nil
	}
	return s
}
