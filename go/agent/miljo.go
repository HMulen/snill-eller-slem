package agent

import (
	"os"
	"path/filepath"
	"strings"
)

// Miljøet: .env i roten av repoet, felles for node/, python/, java/, kotlin/ og go/.
// Go leser ikke .env av seg selv, så det gjøres her. Det som alt står i
// miljøet, vinner.

// Rot er roten av repoet, der data/ og .env ligger. go run kjører fra go/,
// en IDE gjerne fra roten. Begge skal virke.
var Rot = finnRot()

var fraFil = lesEnv(filepath.Join(Rot, ".env"))

// Miljo gir verdien fra miljøet eller .env, eller "". Tom verdi regnes som ingen verdi.
func Miljo(nøkkel string) string {
	if v, ok := os.LookupEnv(nøkkel); ok {
		return v
	}
	return fraFil[nøkkel]
}

// MiljoEller gir verdien, eller standard hvis den mangler.
func MiljoEller(nøkkel, standard string) string {
	if v := Miljo(nøkkel); v != "" {
		return v
	}
	return standard
}

func finnRot() string {
	her, _ := os.Getwd()
	for p := her; ; p = filepath.Dir(p) {
		if info, err := os.Stat(filepath.Join(p, "data")); err == nil && info.IsDir() {
			return p
		}
		if filepath.Dir(p) == p {
			return filepath.Dir(her)
		}
	}
}

func lesEnv(fil string) map[string]string {
	verdier := map[string]string{}
	data, err := os.ReadFile(fil)
	if err != nil {
		return verdier
	}
	for _, linje := range strings.Split(string(data), "\n") {
		linje = strings.TrimSpace(linje)
		i := strings.Index(linje, "=")
		if linje == "" || strings.HasPrefix(linje, "#") || i < 0 {
			continue
		}
		verdi := strings.TrimSpace(linje[i+1:])
		if len(verdi) >= 2 && (verdi[0] == '"' && verdi[len(verdi)-1] == '"' || verdi[0] == '\'' && verdi[len(verdi)-1] == '\'') {
			verdi = verdi[1 : len(verdi)-1]
		}
		verdier[strings.TrimSpace(linje[:i])] = verdi
	}
	return verdier
}
