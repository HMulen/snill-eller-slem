package agent

import (
	"bytes"
	"encoding/json"
	"fmt"
	"math"
	"os"
	"strconv"
	"strings"
)

// Litt JSON uten seremoni. Go sine map-er har ingen rekkefølge, men dataene og
// svarene skal komme ut i samme rekkefølge som i filen, likt med
// JSON.stringify(x, null, 2) i Node. Da får modellen samme tekst uansett språk.
// Objekter leses derfor som *Obj, lister som []any, tall som float64.

// Obj er et JSON-objekt som husker rekkefølgen på feltene.
type Obj struct {
	nokler  []string
	verdier map[string]any
}

// NyObj lager et objekt med feltene i den rekkefølgen de står:
// NyObj("id", 1, "navn", "Ida").
func NyObj(nøklerOgVerdier ...any) *Obj {
	o := &Obj{verdier: map[string]any{}}
	for i := 0; i+1 < len(nøklerOgVerdier); i += 2 {
		o.Sett(nøklerOgVerdier[i].(string), nøklerOgVerdier[i+1])
	}
	return o
}

// Hent gir verdien, eller nil hvis feltet mangler.
func (o *Obj) Hent(nøkkel string) any {
	if o == nil {
		return nil
	}
	return o.verdier[nøkkel]
}

// Tekst gir feltet som tekst, eller "" hvis det mangler eller ikke er tekst.
func (o *Obj) Tekst(nøkkel string) string {
	s, _ := o.Hent(nøkkel).(string)
	return s
}

// Sett legger til et felt bakerst, eller bytter verdien der feltet står.
func (o *Obj) Sett(nøkkel string, verdi any) {
	if _, finnes := o.verdier[nøkkel]; !finnes {
		o.nokler = append(o.nokler, nøkkel)
	}
	o.verdier[nøkkel] = verdi
}

// Fjern tar bort et felt.
func (o *Obj) Fjern(nøkkel string) {
	if _, finnes := o.verdier[nøkkel]; !finnes {
		return
	}
	delete(o.verdier, nøkkel)
	for i, n := range o.nokler {
		if n == nøkkel {
			o.nokler = append(o.nokler[:i:i], o.nokler[i+1:]...)
			break
		}
	}
}

// Nokler gir feltnavnene i rekkefølge.
func (o *Obj) Nokler() []string { return append([]string(nil), o.nokler...) }

// Kopi gir et nytt objekt med de samme feltene (grunn kopi).
func (o *Obj) Kopi() *Obj {
	k := NyObj()
	for _, n := range o.nokler {
		k.Sett(n, o.verdier[n])
	}
	return k
}

// Les leser en JSON-fil.
func Les(fil string) (any, error) {
	data, err := os.ReadFile(fil)
	if err != nil {
		return nil, fmt.Errorf("kunne ikke lese %s: %w", fil, err)
	}
	return FraTekst(data)
}

// LesListe leser en JSON-fil som er en liste med objekter.
func LesListe(fil string) ([]*Obj, error) {
	v, err := Les(fil)
	if err != nil {
		return nil, err
	}
	return SomObjListe(v), nil
}

// LesObj leser en JSON-fil som er ett objekt.
func LesObj(fil string) (*Obj, error) {
	v, err := Les(fil)
	if err != nil {
		return nil, err
	}
	o, _ := v.(*Obj)
	return o, nil
}

// SomObjListe gjør en []any med objekter om til []*Obj.
func SomObjListe(v any) []*Obj {
	liste, _ := v.([]any)
	ut := make([]*Obj, 0, len(liste))
	for _, e := range liste {
		if o, ok := e.(*Obj); ok {
			ut = append(ut, o)
		}
	}
	return ut
}

// FraTekst leser JSON og beholder rekkefølgen på feltene.
func FraTekst(data []byte) (any, error) {
	dek := json.NewDecoder(bytes.NewReader(data))
	dek.UseNumber()
	v, err := lesVerdi(dek)
	if err != nil {
		return nil, fmt.Errorf("ugyldig JSON: %w", err)
	}
	return v, nil
}

func lesVerdi(dek *json.Decoder) (any, error) {
	t, err := dek.Token()
	if err != nil {
		return nil, err
	}
	switch v := t.(type) {
	case json.Delim:
		switch v {
		case '{':
			o := NyObj()
			for dek.More() {
				nt, err := dek.Token()
				if err != nil {
					return nil, err
				}
				verdi, err := lesVerdi(dek)
				if err != nil {
					return nil, err
				}
				o.Sett(nt.(string), verdi)
			}
			_, err := dek.Token()
			return o, err
		case '[':
			liste := []any{}
			for dek.More() {
				verdi, err := lesVerdi(dek)
				if err != nil {
					return nil, err
				}
				liste = append(liste, verdi)
			}
			_, err := dek.Token()
			return liste, err
		}
	case json.Number:
		return v.Float64()
	}
	return t, nil
}

// Pent skriver med innrykk på to mellomrom, som JSON.stringify(x, null, 2).
func Pent(v any) string {
	var sb strings.Builder
	skriv(&sb, v, "  ", "")
	return sb.String()
}

// Kompakt skriver på én linje, som JSON.stringify(x).
func Kompakt(v any) string {
	var sb strings.Builder
	skriv(&sb, v, "", "")
	return sb.String()
}

func skriv(sb *strings.Builder, v any, innrykk, nå string) {
	neste := nå + innrykk
	switch x := v.(type) {
	case nil:
		sb.WriteString("null")
	case string:
		streng(sb, x)
	case bool:
		sb.WriteString(strconv.FormatBool(x))
	case float64:
		sb.WriteString(tall(x))
	case int:
		sb.WriteString(strconv.Itoa(x))
	case *Obj:
		if x == nil || len(x.nokler) == 0 {
			sb.WriteString("{}")
			return
		}
		sb.WriteByte('{')
		for i, n := range x.nokler {
			if i > 0 {
				sb.WriteByte(',')
			}
			if innrykk != "" {
				sb.WriteString("\n" + neste)
			}
			streng(sb, n)
			if innrykk != "" {
				sb.WriteString(": ")
			} else {
				sb.WriteByte(':')
			}
			skriv(sb, x.verdier[n], innrykk, neste)
		}
		if innrykk != "" {
			sb.WriteString("\n" + nå)
		}
		sb.WriteByte('}')
	case []*Obj:
		liste := make([]any, len(x))
		for i, o := range x {
			liste[i] = o
		}
		skriv(sb, liste, innrykk, nå)
	case []string:
		liste := make([]any, len(x))
		for i, s := range x {
			liste[i] = s
		}
		skriv(sb, liste, innrykk, nå)
	case []any:
		if len(x) == 0 {
			sb.WriteString("[]")
			return
		}
		sb.WriteByte('[')
		for i, e := range x {
			if i > 0 {
				sb.WriteByte(',')
			}
			if innrykk != "" {
				sb.WriteString("\n" + neste)
			}
			skriv(sb, e, innrykk, neste)
		}
		if innrykk != "" {
			sb.WriteString("\n" + nå)
		}
		sb.WriteByte(']')
	default:
		streng(sb, fmt.Sprint(x))
	}
}

// 8.0 blir 8 og 7.5 blir 7.5, som i JavaScript.
func tall(f float64) string {
	if math.IsNaN(f) || math.IsInf(f, 0) {
		return "null"
	}
	if f == math.Trunc(f) && math.Abs(f) < 1e15 {
		return strconv.FormatInt(int64(f), 10)
	}
	return strconv.FormatFloat(f, 'f', -1, 64)
}

func streng(sb *strings.Builder, s string) {
	sb.WriteByte('"')
	for _, r := range s {
		switch r {
		case '"':
			sb.WriteString(`\"`)
		case '\\':
			sb.WriteString(`\\`)
		case '\n':
			sb.WriteString(`\n`)
		case '\r':
			sb.WriteString(`\r`)
		case '\t':
			sb.WriteString(`\t`)
		case '\b':
			sb.WriteString(`\b`)
		case '\f':
			sb.WriteString(`\f`)
		default:
			if r < 0x20 {
				fmt.Fprintf(sb, `\u%04x`, r)
			} else {
				sb.WriteRune(r)
			}
		}
	}
	sb.WriteByte('"')
}

// Tall gir et tall fra dataene som float64, eller 0.
func Tall(v any) float64 {
	f, _ := v.(float64)
	return f
}
