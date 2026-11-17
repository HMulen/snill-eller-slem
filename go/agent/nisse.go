package agent

import (
	"context"
	"fmt"
)

// En nisse er en agent med egen jobb, egen system-prompt og egne verktøy.
// For verksmesteren ser den ut som et helt vanlig verktøy: den sender et
// oppdrag og får tekst tilbake. At nissen kjører sin egen løkke imens, merker
// verksmesteren ikke noe til.

const nisseSkjema = `{
  "type": "object",
  "properties": {
    "oppdrag": {
      "type": "string",
      "description": "Hele oppdraget, med alt nissen trenger å vite. Nissen har ikke sett noe av det du har sett, så ta med navn, perioder, hva du vil ha tilbake og i hvilken form."
    }
  },
  "required": ["oppdrag"]
}`

// Nisse gjør et oppsett om til et verktøy for en annen agent.
//
// verktøynavn: det verksmesteren kaller, ASCII (spor_kalendernissen).
// beskrivelse: det verksmesteren leser når den velger nisse. Skriv hva nissen
// kan og hva den trenger å få vite.
// oppsett: navn, ikon, system og verktøy, der ikon kan være tom. Uten System er
// nissen en stub, og da sendes den ikke til modellen, akkurat som verktøy med
// Kjor == nil.
func Nisse(verktøynavn, beskrivelse string, oppsett Oppsett) Verktoy {
	v := Verktoy{Navn: verktøynavn, Beskrivelse: beskrivelse, Skjema: nisseSkjema, nisse: oppsett.Navn}
	if oppsett.System == "" {
		return v
	}
	if oppsett.Ikon == "" {
		oppsett.Ikon = "🧝"
	}
	v.Kjor = func(ctx context.Context, inn Inndata) (any, error) {
		svar, err := KjorAgent(ctx, oppsett, inn.Tekst("oppdrag"))
		if err != nil {
			return nil, err
		}
		// Verksmesteren må få vite at nissen ikke ble ferdig, ellers tror den
		// at et halvt svar er hele svaret.
		if svar.Stoppet != "" {
			tekst := svar.Tekst
			if tekst == "" {
				tekst = "(ingen tekst)"
			}
			return fmt.Sprintf("%s\n\n[%s ble ikke ferdig: %s. Svaret over kan være ufullstendig.]", tekst, oppsett.Navn, svar.Stoppet), nil
		}
		if svar.Tekst == "" {
			return fmt.Sprintf("[%s svarte ikke med tekst]", oppsett.Navn), nil
		}
		return svar.Tekst, nil
	}
	return v
}
