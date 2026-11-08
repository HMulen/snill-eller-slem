// go run ./sjekk: ett kort kall som viser at nøkkelen og modellen virker,
// eller sier hva som er galt. Kjør den før start, ikke etter.
package main

import (
	"context"
	"errors"
	"fmt"
	"os"
	"strings"

	"github.com/anthropics/anthropic-sdk-go"

	"nisseverksted/agent"
)

var adresse = agent.MiljoEller("ANTHROPIC_BASE_URL", "https://api.anthropic.com")

func main() {
	fmt.Println("Modell:  " + agent.Modell)
	fmt.Println("Adresse: " + adresse)

	k, err := agent.HentKlient()
	if err == nil {
		var svar *anthropic.Message
		svar, err = k.Messages.New(context.Background(), anthropic.MessageNewParams{
			Model:        anthropic.Model(agent.Modell),
			MaxTokens:    1000,
			OutputConfig: anthropic.OutputConfigParam{Effort: anthropic.OutputConfigEffortLow},
			Messages:     []anthropic.MessageParam{anthropic.NewUserMessage(anthropic.NewTextBlock("Svar med ett ord: ok"))},
		})
		if err == nil {
			tekst := ""
			for _, b := range svar.Content {
				if t, ok := b.AsAny().(anthropic.TextBlock); ok {
					tekst = strings.TrimSpace(t.Text)
					break
				}
			}
			fmt.Printf("\n✓ Det virker. Modellen svarte «%s». God jul i verkstedet.\n", tekst)
			return
		}
	}
	fmt.Fprintln(os.Stderr, "\n✖ "+forklar(err))
	os.Exit(1)
}

func forklar(err error) string {
	var apiFeil *anthropic.Error
	if errors.As(err, &apiFeil) {
		switch apiFeil.StatusCode {
		case 401:
			return "Nøkkelen ble avvist (401). Sjekk at hele nøkkelen er limt inn i .env, uten mellomrom eller anførselstegn."
		case 403:
			return "Nøkkelen har ikke tilgang (403): " + apiFeil.Error()
		case 404:
			return "Fant ikke modellen «" + agent.Modell + "» (404). Sett MODELL i .env til en modell nøkkelen har tilgang til."
		case 429:
			return "For mange kall eller kostnadstaket er nådd (429). Vent litt, eller si fra til arrangørene."
		}
		return fmt.Sprintf("API-et svarte %d: %s", apiFeil.StatusCode, apiFeil.Error())
	}
	if strings.Contains(err.Error(), "ANTHROPIC_API_KEY") {
		return err.Error()
	}
	return "Kom ikke fram til " + adresse + ". Sjekk nettet, VPN og eventuell proxy."
}
