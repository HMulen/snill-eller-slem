package agent

import (
	"context"
	"encoding/json"
	"fmt"
	"strconv"
	"strings"
)

// Et verktøy er en definisjon (det modellen ser) og en kjør-funksjon (det som
// faktisk skjer). Skjemaet er JSON Schema for argumentene, skrevet som tekst.
// Kjor == nil betyr stub, og da sendes verktøyet ikke til modellen.
//
// Kjor får argumentene fra modellen og returnerer en string, eller noe som blir
// JSON (*Obj, []any, []*Obj, tall). Gir den en error, får modellen feilmeldingen
// tilbake og kan prøve igjen.
type Verktoy struct {
	Navn        string
	Beskrivelse string
	Skjema      string
	Kjor        func(ctx context.Context, inn Inndata) (any, error)

	// Navnet på nissen når verktøyet er en nisse (se Nisse), ellers tom.
	// Da viser verkstedvisningen et oppdrag i stedet for et verktøykall.
	nisse string
}

// IngenArgumenter er skjemaet for et verktøy uten argumenter.
const IngenArgumenter = `{ "type": "object", "properties": {} }`

// Inndata er argumentene modellen sendte til et verktøy. Alt er valgfritt
// herfra: et argument som mangler, gir "" eller nil. Argumenter verktøyet
// ikke spør etter, ignoreres.
type Inndata struct{ verdier *Obj }

// Tekst gir argumentet som tekst, også om modellen sendte et tall. "" hvis det mangler.
func (i Inndata) Tekst(navn string) string {
	switch v := i.verdier.Hent(navn).(type) {
	case nil:
		return ""
	case string:
		return v
	case float64:
		return tall(v)
	default:
		return Kompakt(v)
	}
}

// Finnes sier om argumentet er sendt (og ikke null).
func (i Inndata) Finnes(navn string) bool { return i.verdier.Hent(navn) != nil }

// Tall gir argumentet som tall, også om modellen sendte «2» som tekst.
// ok er false hvis det mangler. Tekst som ikke er et tall, gir NaN.
func (i Inndata) Tall(navn string) (f float64, ok bool) {
	switch v := i.verdier.Hent(navn).(type) {
	case nil:
		return 0, false
	case float64:
		return v, true
	case string:
		f, err := strconv.ParseFloat(strings.TrimSpace(v), 64)
		if err != nil {
			return nan(), true
		}
		return f, true
	default:
		return nan(), true
	}
}

// Alle gir alle argumentene, slik de kom.
func (i Inndata) Alle() *Obj { return i.verdier }

func nan() float64 { var z float64; return z / z }

// sjekkSkjema stopper med en gang hvis skjemaet ikke er gyldig JSON.
func (v Verktoy) sjekkSkjema() map[string]json.RawMessage {
	var s map[string]json.RawMessage
	if err := json.Unmarshal([]byte(v.Skjema), &s); err != nil {
		panic(fmt.Sprintf("skjemaet til %s er ikke gyldig JSON: %v", v.Navn, err))
	}
	return s
}
