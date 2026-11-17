// Package agent er agentløkken. Hele «agent-greia» er dette: spør modellen,
// kjør verktøyene den ber om, send resultatene tilbake, gjenta til den er ferdig.
// En nisse er bare en agent som kjører den samme løkken på oppdrag fra en annen.
package agent

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"regexp"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"unicode/utf16"

	"github.com/anthropics/anthropic-sdk-go"
	"github.com/anthropics/anthropic-sdk-go/option"
)

// Modell kan overstyres med MODELL i .env.
var Modell = MiljoEller("MODELL", "claude-sonnet-5-5")

// Stopper en agent som går i ring før den brenner opp kostnadstaket.
// Gjelder per agent: verksmesteren og hver nisse har hver sine runder.
var maxIterasjoner = func() int {
	n, err := strconv.Atoi(MiljoEller("MAX_ITERASJONER", "10"))
	if err != nil {
		return 10
	}
	return n
}()

// Verksmesteren er nivå 0, nissene nivå 1. Nisser som setter ut jobb til egne
// nisser er nivå 2. Dypere enn det blir det fort nisser som kaller hverandre i ring.
const maxDybde = 2

// Nivået og hvem som ga oppdraget følger med i context, så nissene får riktig
// innrykk i loggen uten at hvert verktøy må sende det videre. Det virker også
// når nissene kjører samtidig.
type dybdeNokkel struct{}
type forelderNokkel struct{}

func dybde(ctx context.Context) int {
	if d, ok := ctx.Value(dybdeNokkel{}).(int); ok {
		return d
	}
	return -1
}

// forelder er navnet på agenten som ga oppdraget, eller nil for verksmesteren.
func forelder(ctx context.Context) any {
	if f, ok := ctx.Value(forelderNokkel{}).(string); ok {
		return f
	}
	return nil
}

// Forbruk er tokenforbruket for hele kjøringen, alle agentene til sammen.
// Skrives ut når verksmesteren er ferdig, så dere ser hva flere nisser koster.
var Forbruk struct {
	Kall, Inn, Ut atomic.Int64
}

// Oppsett er en agent: navn og ikon i loggen, system-prompten og verktøyene.
// Uten System (tom tekst) er en nisse en stub, og da sendes den ikke til modellen.
type Oppsett struct {
	Navn    string
	Ikon    string
	System  string
	Verktoy []Verktoy
}

// Svar er det en agent kom fram til. Stoppet er "", "refusal", "max_tokens"
// eller "max_iterasjoner".
type Svar struct {
	Tekst   string
	Stoppet string
	Runder  int
}

var (
	klient      anthropic.Client
	klientLaget bool
	klientLaas  sync.Mutex
)

// HentKlient gir klienten, eller en feil hvis nøkkelen mangler.
func HentKlient() (*anthropic.Client, error) {
	klientLaas.Lock()
	defer klientLaas.Unlock()
	nøkkel := Miljo("ANTHROPIC_API_KEY")
	if nøkkel == "" {
		return nil, errors.New("Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.")
	}
	if !klientLaget {
		valg := []option.RequestOption{option.WithAPIKey(nøkkel)}
		if adresse := Miljo("ANTHROPIC_BASE_URL"); adresse != "" {
			valg = append(valg, option.WithBaseURL(adresse))
		}
		klient = anthropic.NewClient(valg...)
		klientLaget = true
	}
	return &klient, nil
}

// KjorAgent kjører en agent til den er ferdig. ctx bærer nivået: verksmesteren
// startes med context.Background(), nissene får ctx fra verktøyet.
func KjorAgent(ctx context.Context, oppsett Oppsett, oppgave string) (Svar, error) {
	nivå := dybde(ctx) + 1
	fra := forelder(ctx)
	navn := oppsett.Navn
	if navn == "" {
		navn = "agent"
	}
	ikon := oppsett.Ikon
	if ikon == "" {
		ikon = "🤖"
	}
	if nivå == 0 {
		nyHendelsesfil()
	}
	// Krasjet agenten, skal visningen likevel få vite at den er ferdig.
	ferdigMedFeil := func(err error) {
		if nivå == 0 {
			hendelse("ferdig", "agent", navn, "tekst", kutt(err.Error(), 600), "stoppet", "feil",
				"kall", int(Forbruk.Kall.Load()), "inn", int(Forbruk.Inn.Load()), "ut", int(Forbruk.Ut.Load()))
		} else {
			hendelse("svar", "agent", navn, "til", fra, "tekst", kutt(err.Error(), 300), "stoppet", "feil")
		}
	}
	if nivå > maxDybde {
		err := fmt.Errorf("%s er for dypt nede (nivå %d, maks %d). La verksmesteren fordele jobben i stedet.", navn, nivå, maxDybde)
		ferdigMedFeil(err)
		return Svar{}, err
	}
	hendelse("start", "agent", navn, "ikon", ikon, "niva", nivå, "forelder", fra, "tekst", kutt(oppgave, 300))
	svar, err := løkke(ctx, oppsett, navn, ikon, oppgave, nivå)
	if nivå == 0 {
		fmt.Println(grå(fmt.Sprintf("\n🎄 %d kall til modellen, %s tokens inn, %s ut", Forbruk.Kall.Load(), tusen(Forbruk.Inn.Load()), tusen(Forbruk.Ut.Load()))))
	}
	switch {
	case err != nil:
		ferdigMedFeil(err)
	case nivå == 0:
		hendelse("ferdig", "agent", navn, "tekst", kutt(svar.Tekst, 600), "stoppet", tekstEllerNull(svar.Stoppet),
			"kall", int(Forbruk.Kall.Load()), "inn", int(Forbruk.Inn.Load()), "ut", int(Forbruk.Ut.Load()))
	default:
		hendelse("svar", "agent", navn, "til", fra, "tekst", kutt(svar.Tekst, 300), "stoppet", tekstEllerNull(svar.Stoppet))
	}
	return svar, err
}

func løkke(ctx context.Context, oppsett Oppsett, navn, ikon, oppgave string, nivå int) (Svar, error) {
	logg := lagLogg(navn, ikon, nivå)

	// Bare verktøy med en kjør-funksjon sendes til modellen. Stubbene blir med
	// av seg selv når dere implementerer dem.
	etterNavn := map[string]Verktoy{}
	var navnene []string
	tools := []anthropic.ToolUnionParam{}
	for _, v := range oppsett.Verktoy {
		if v.Kjor == nil {
			continue
		}
		etterNavn[v.Navn] = v
		navnene = append(navnene, v.Navn)
		t := tilTool(v)
		tools = append(tools, anthropic.ToolUnionParam{OfTool: &t})
	}

	if nivå > 0 {
		logg.skriv("📨 "+kort(oppgave, 500), grå)
	}
	messages := []anthropic.MessageParam{anthropic.NewUserMessage(anthropic.NewTextBlock(oppgave))}
	sisteTekst := ""

	k, err := HentKlient()
	if err != nil {
		return Svar{}, err
	}
	for runde := 1; runde <= maxIterasjoner; runde++ {
		params := anthropic.MessageNewParams{
			Model:        anthropic.Model(Modell),
			MaxTokens:    16000,
			OutputConfig: anthropic.OutputConfigParam{Effort: anthropic.OutputConfigEffortMedium},
			Tools:        tools,
			Messages:     messages,
		}
		if oppsett.System != "" {
			params.System = []anthropic.TextBlockParam{{Text: oppsett.System}}
		}
		svar, err := k.Messages.New(ctx, params)
		if err != nil {
			return Svar{}, err
		}

		messages = append(messages, svar.ToParam())
		inn := svar.Usage.InputTokens + svar.Usage.CacheCreationInputTokens + svar.Usage.CacheReadInputTokens
		Forbruk.Kall.Add(1)
		Forbruk.Inn.Add(inn)
		Forbruk.Ut.Add(svar.Usage.OutputTokens)
		hendelse("tenker", "agent", navn, "runde", runde, "inn", int(inn), "ut", int(svar.Usage.OutputTokens))

		var tekster []string
		for _, b := range svar.Content {
			if t, ok := b.AsAny().(anthropic.TextBlock); ok {
				tekster = append(tekster, t.Text)
			}
		}
		tekst := strings.TrimSpace(strings.Join(tekster, "\n"))
		stopp := string(svar.StopReason)
		if tekst != "" {
			sisteTekst = tekst
			// Det verksmesteren svarer til slutt, vises i sin helhet. Alt annet er
			// mellomregning og vises dempet, så loggen er til å følge med på.
			ferdig := stopp != "tool_use"
			switch {
			case ferdig && nivå == 0:
				logg.skriv(tekst, nil)
			case ferdig:
				logg.skriv(kort(tekst, 600), grå)
			default:
				logg.skriv(tekst, grå)
			}
		}

		switch stopp {
		case "end_turn":
			return Svar{sisteTekst, "", runde}, nil
		case "refusal":
			grunn := string(svar.StopDetails.Category)
			if grunn == "" {
				grunn = "ukjent grunn"
			}
			logg.skriv("✖ Modellen avslo ("+grunn+").", oransje)
			return Svar{sisteTekst, "refusal", runde}, nil
		case "max_tokens":
			logg.skriv("✖ Svaret ble kuttet (max_tokens).", oransje)
			return Svar{sisteTekst, "max_tokens", runde}, nil
		}

		// Modellen kan be om flere verktøy samtidig. De kjøres ett og ett, og alle
		// resultatene må tilbake i én og samme melding.
		var resultater []anthropic.ContentBlockParamUnion
		for _, b := range svar.Content {
			kall, ok := b.AsAny().(anthropic.ToolUseBlock)
			if !ok {
				continue
			}
			input, _ := FraTekst([]byte(kall.JSON.Input.Raw()))
			inn, _ := input.(*Obj)
			if inn == nil {
				inn = NyObj()
			}
			logg.skriv(oransje("→ "+kall.Name)+grå(" "+kort(Kompakt(inn), 200)), nil)
			nissensCtx := context.WithValue(context.WithValue(ctx, dybdeNokkel{}, nivå), forelderNokkel{}, navn)
			resultater = append(resultater, kjørVerktøy(nissensCtx, etterNavn, navnene, kall, inn, logg, navn))
		}
		messages = append(messages, anthropic.NewUserMessage(resultater...))
	}

	logg.skriv(fmt.Sprintf("✖ Stoppet etter %d runder (MAX_ITERASJONER).", maxIterasjoner), oransje)
	return Svar{sisteTekst, "max_iterasjoner", maxIterasjoner}, nil
}

// agent er den som kaller verktøyet. Er verktøyet en nisse, blir det et oppdrag
// i hendelsesfilen. Nissen skriver selv når den starter og svarer.
func kjørVerktøy(ctx context.Context, etterNavn map[string]Verktoy, navnene []string, kall anthropic.ToolUseBlock, inn *Obj, logg logger, agent string) anthropic.ContentBlockParamUnion {
	verktøyHendelse := func(feil bool) {
		hendelse("verktoy", "agent", agent, "verktoy", kall.Name, "input", kutt(Kompakt(inn), 200), "feil", feil)
	}
	v, finnes := etterNavn[kall.Name]
	if !finnes {
		verktøyHendelse(true)
		return feil(kall, fmt.Sprintf("Ukjent verktøy «%s». Gyldige: %s", kall.Name, strings.Join(navnene, ", ")), logg)
	}
	if v.nisse != "" {
		hendelse("oppdrag", "agent", agent, "til", v.nisse, "verktoy", kall.Name, "tekst", kutt(inn.Tekst("oppdrag"), 300))
	}
	resultat, err := kjørTrygt(ctx, v, inn)
	if v.nisse == "" {
		verktøyHendelse(err != nil)
	}
	if err != nil {
		// Modellen får feilen tilbake og kan prøve på nytt.
		return feil(kall, err.Error(), logg)
	}
	tekst, erTekst := resultat.(string)
	if !erTekst {
		tekst = Pent(resultat)
	}
	logg.skriv(fmt.Sprintf("  ✓ %s: %d tegn tilbake", kall.Name, len(utf16.Encode([]rune(tekst)))), grønn)
	return anthropic.NewToolResultBlock(kall.ID, tekst, false)
}

// Et verktøy som får panikk, skal bli en feil modellen ser, ikke et krasj.
func kjørTrygt(ctx context.Context, v Verktoy, inn *Obj) (resultat any, err error) {
	defer func() {
		if r := recover(); r != nil {
			err = fmt.Errorf("%v", r)
		}
	}()
	return v.Kjor(ctx, Inndata{inn})
}

func feil(kall anthropic.ToolUseBlock, melding string, logg logger) anthropic.ContentBlockParamUnion {
	logg.skriv("  ✖ "+kall.Name+": "+melding, oransje)
	return anthropic.NewToolResultBlock(kall.ID, melding, true)
}

// Slik modellen ser verktøyet. properties sendes som rå JSON, så rekkefølgen
// er den samme som i skjemaet.
func tilTool(v Verktoy) anthropic.ToolParam {
	s := v.sjekkSkjema()
	input := anthropic.ToolInputSchemaParam{}
	if p, ok := s["properties"]; ok {
		input.Properties = p
	}
	if r, ok := s["required"]; ok {
		var påkrevd []string
		_ = json.Unmarshal(r, &påkrevd)
		input.Required = påkrevd
	}
	return anthropic.ToolParam{Name: v.Navn, Description: anthropic.String(v.Beskrivelse), InputSchema: input}
}

// ── Logg ──
// Hver agent får sin farge og sitt innrykk, så overleveringene synes:
//   🎅 verksmesteren → spor_kalendernissen
//     📅 kalendernissen → les_kalender

var farger = []int{208, 39, 141, 70, 214, 45, 170, 118}

func grå(t string) string     { return "\x1b[90m" + t + "\x1b[0m" }
func oransje(t string) string { return "\x1b[38;5;208m" + t + "\x1b[0m" }
func grønn(t string) string   { return "\x1b[32m" + t + "\x1b[0m" }

type logger struct{ merke string }

var utLaas sync.Mutex

func lagLogg(navn, ikon string, nivå int) logger {
	sum := 0
	for _, r := range navn {
		sum += int(r)
	}
	return logger{fmt.Sprintf("%s\x1b[38;5;%dm%s %s\x1b[0m", strings.Repeat("  ", nivå), farger[sum%len(farger)], ikon, navn)}
}

func (l logger) skriv(tekst string, stil func(string) string) {
	if stil == nil {
		stil = func(t string) string { return t }
	}
	var sb strings.Builder
	for _, linje := range strings.Split(tekst, "\n") {
		sb.WriteString(l.merke + " " + stil(linje) + "\n")
	}
	utLaas.Lock()
	defer utLaas.Unlock()
	fmt.Fprint(os.Stdout, sb.String())
}

var tusenRe = regexp.MustCompile(`(\d)(\d{3})($|\s)`)

// tusen skriver 76335 som «76 335».
func tusen(n int64) string {
	s := strconv.FormatInt(n, 10)
	for {
		ny := tusenRe.ReplaceAllString(s, "$1 $2$3")
		if ny == s {
			return s
		}
		s = ny
	}
}

// kort teller i UTF-16-enheter, som JavaScript, så loggen kutter likt.
func kort(tekst string, maks int) string {
	enheter := utf16.Encode([]rune(tekst))
	if len(enheter) <= maks {
		return tekst
	}
	return string(utf16.Decode(enheter[:maks])) + fmt.Sprintf(" … (%d tegn)", len(enheter))
}
