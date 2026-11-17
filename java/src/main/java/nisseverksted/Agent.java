package nisseverksted;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUnion;
import com.anthropic.models.messages.ToolUseBlock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Agentløkken. Hele «agent-greia» er dette: spør modellen, kjør verktøyene
 * den ber om, send resultatene tilbake, gjenta til den er ferdig.
 * En nisse er bare en agent som kjører den samme løkken på oppdrag fra en annen.
 */
public final class Agent {
    private Agent() {}

    public static final String MODELL = Miljo.hent("MODELL", "claude-sonnet-5-5");

    // Stopper en agent som går i ring før den brenner opp kostnadstaket.
    // Gjelder per agent: verksmesteren og hver nisse har hver sine runder.
    static final int MAX_ITERASJONER = Integer.parseInt(Miljo.hent("MAX_ITERASJONER", "10"));

    // Verksmesteren er nivå 0, nissene nivå 1. Nisser som setter ut jobb til egne
    // nisser er nivå 2. Dypere enn det blir det fort nisser som kaller hverandre i ring.
    static final int MAX_DYBDE = 2;

    // Holder rede på hvor dypt vi er og hvem som ga oppdraget, så nissene får
    // riktig innrykk i loggen uten at hvert verktøy må sende det videre. Arves av
    // nye tråder, så det virker også når nissene kjører samtidig.
    private static final InheritableThreadLocal<Integer> DYBDE = new InheritableThreadLocal<>() {
        @Override
        protected Integer initialValue() {
            return -1;
        }
    };
    private static final InheritableThreadLocal<String> FORELDER = new InheritableThreadLocal<>();

    /**
     * Tokenforbruket for hele kjøringen, alle agentene til sammen. Skrives ut når
     * verksmesteren er ferdig, så dere ser hva flere nisser koster.
     */
    public static final class Forbruk {
        public final AtomicLong kall = new AtomicLong();
        public final AtomicLong inn = new AtomicLong();
        public final AtomicLong ut = new AtomicLong();
    }

    public static final Forbruk forbruk = new Forbruk();

    /** stoppet er null, "refusal", "max_tokens" eller "max_iterasjoner". */
    public record Svar(String tekst, String stoppet, int runder) {}

    private static AnthropicClient klient;

    public static synchronized AnthropicClient hentKlient() {
        String nøkkel = Miljo.hent("ANTHROPIC_API_KEY");
        if (nøkkel == null) {
            throw new IllegalStateException("Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.");
        }
        if (klient == null) {
            AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder().fromEnv().apiKey(nøkkel);
            String adresse = Miljo.hent("ANTHROPIC_BASE_URL");
            if (adresse != null) b.baseUrl(adresse);
            klient = b.build();
        }
        return klient;
    }

    public static Svar kjørAgent(Oppsett oppsett, String oppgave) {
        int nivå = DYBDE.get() + 1;
        String forelder = FORELDER.get();
        String navn = oppsett.navn() != null ? oppsett.navn() : "agent";
        String ikon = oppsett.ikon() != null ? oppsett.ikon() : "🤖";
        if (nivå == 0) Hendelser.nyFil();
        try {
            if (nivå > MAX_DYBDE) {
                throw new IllegalStateException(navn + " er for dypt nede (nivå " + nivå + ", maks " + MAX_DYBDE + "). La verksmesteren fordele jobben i stedet.");
            }
            Hendelser.skriv("start", "agent", navn, "ikon", ikon, "niva", nivå, "forelder", forelder, "tekst", Hendelser.kutt(oppgave, 300));
            Svar svar = løkke(oppsett, navn, ikon, oppgave, nivå, forelder);
            if (nivå == 0) {
                System.out.println(grå("\n🎄 " + forbruk.kall.get() + " kall til modellen, " + tall(forbruk.inn.get()) + " tokens inn, " + tall(forbruk.ut.get()) + " ut"));
                Hendelser.skriv("ferdig", "agent", navn, "tekst", Hendelser.kutt(svar.tekst(), 600), "stoppet", svar.stoppet(),
                        "kall", forbruk.kall.get(), "inn", forbruk.inn.get(), "ut", forbruk.ut.get());
            } else {
                Hendelser.skriv("svar", "agent", navn, "til", forelder, "tekst", Hendelser.kutt(svar.tekst(), 300), "stoppet", svar.stoppet());
            }
            return svar;
        } catch (RuntimeException e) {
            // Krasjet agenten, skal visningen likevel få vite at den er ferdig.
            String melding = e.getMessage() != null ? e.getMessage() : e.toString();
            if (nivå == 0) {
                Hendelser.skriv("ferdig", "agent", navn, "tekst", Hendelser.kutt(melding, 600), "stoppet", "feil",
                        "kall", forbruk.kall.get(), "inn", forbruk.inn.get(), "ut", forbruk.ut.get());
            } else {
                Hendelser.skriv("svar", "agent", navn, "til", forelder, "tekst", Hendelser.kutt(melding, 300), "stoppet", "feil");
            }
            throw e;
        }
    }

    private static Svar løkke(Oppsett oppsett, String navn, String ikon, String oppgave, int nivå, String forelder) {
        Logg logg = new Logg(navn, ikon, nivå);

        // Bare verktøy med en kjør-funksjon sendes til modellen. Stubbene blir med
        // av seg selv når dere implementerer dem.
        Map<String, Verktoy> etterNavn = new LinkedHashMap<>();
        for (Verktoy v : oppsett.verktøy()) if (v.kjør() != null) etterNavn.put(v.navn(), v);
        List<ToolUnion> tools = etterNavn.values().stream().map(v -> ToolUnion.ofTool(v.tilTool())).toList();

        if (nivå > 0) logg.skriv("📨 " + kort(oppgave, 500), Agent::grå);
        List<MessageParam> messages = new ArrayList<>();
        messages.add(MessageParam.ofUser(oppgave));
        String sisteTekst = "";

        for (int runde = 1; runde <= MAX_ITERASJONER; runde++) {
            MessageCreateParams.Builder params = MessageCreateParams.builder()
                    .model(MODELL)
                    .maxTokens(16000L)
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.MEDIUM).build())
                    .tools(tools)
                    .messages(messages);
            if (oppsett.system() != null) params.system(oppsett.system());
            Message svar = hentKlient().messages().create(params.build());

            messages.add(svar.toParam());
            long inn = svar.usage().inputTokens()
                    + svar.usage().cacheCreationInputTokens().orElse(0L)
                    + svar.usage().cacheReadInputTokens().orElse(0L);
            forbruk.kall.incrementAndGet();
            forbruk.inn.addAndGet(inn);
            forbruk.ut.addAndGet(svar.usage().outputTokens());
            Hendelser.skriv("tenker", "agent", navn, "runde", runde, "inn", inn, "ut", svar.usage().outputTokens());

            String stopp = svar.stopReason().map(Object::toString).orElse("");
            String tekst = svar.content().stream()
                    .flatMap(b -> b.text().stream())
                    .map(TextBlock::text)
                    .collect(Collectors.joining("\n"))
                    .strip();
            if (!tekst.isEmpty()) {
                sisteTekst = tekst;
                // Det verksmesteren svarer til slutt, vises i sin helhet. Alt annet er
                // mellomregning og vises dempet, så loggen er til å følge med på.
                boolean ferdig = !stopp.equals("tool_use");
                if (ferdig && nivå == 0) logg.skriv(tekst);
                else logg.skriv(ferdig ? kort(tekst, 600) : tekst, Agent::grå);
            }

            switch (stopp) {
                case "end_turn" -> {
                    return new Svar(sisteTekst, null, runde);
                }
                case "refusal" -> {
                    String grunn = svar.stopDetails().flatMap(d -> d.category().map(Object::toString)).orElse("ukjent grunn");
                    logg.skriv("✖ Modellen avslo (" + grunn + ").", Agent::oransje);
                    return new Svar(sisteTekst, "refusal", runde);
                }
                case "max_tokens" -> {
                    logg.skriv("✖ Svaret ble kuttet (max_tokens).", Agent::oransje);
                    return new Svar(sisteTekst, "max_tokens", runde);
                }
                default -> {}
            }

            // Modellen kan be om flere verktøy samtidig. De kjøres ett og ett, og alle
            // resultatene må tilbake i én og samme melding.
            List<ContentBlockParam> resultater = new ArrayList<>();
            for (ContentBlock blokk : svar.content()) {
                ToolUseBlock kall = blokk.toolUse().orElse(null);
                if (kall == null) continue;
                @SuppressWarnings("unchecked")
                Map<String, Object> input = kall._input().convert(Map.class);
                logg.skriv(oransje("→ " + kall.name()) + grå(" " + kort(Json.kompakt(input), 200)));
                DYBDE.set(nivå);
                FORELDER.set(navn);
                try {
                    resultater.add(kjørVerktøy(etterNavn, kall, input, logg, navn));
                } finally {
                    DYBDE.set(nivå - 1);
                    FORELDER.set(forelder);
                }
            }
            messages.add(MessageParam.ofUserOfContentBlockParams(resultater));
        }

        logg.skriv("✖ Stoppet etter " + MAX_ITERASJONER + " runder (MAX_ITERASJONER).", Agent::oransje);
        return new Svar(sisteTekst, "max_iterasjoner", MAX_ITERASJONER);
    }

    // agent er den som kaller verktøyet. Er verktøyet en nisse, blir det et oppdrag
    // i hendelsesfilen. Nissen skriver selv når den starter og svarer.
    private static ContentBlockParam kjørVerktøy(Map<String, Verktoy> etterNavn, ToolUseBlock kall, Map<String, Object> input, Logg logg, String agent) {
        Verktoy v = etterNavn.get(kall.name());
        String inndata = Hendelser.kutt(Json.kompakt(input), 200);
        if (v == null) {
            Hendelser.skriv("verktoy", "agent", agent, "verktoy", kall.name(), "input", inndata, "feil", true);
            return feil(kall, "Ukjent verktøy «" + kall.name() + "». Gyldige: " + String.join(", ", etterNavn.keySet()), logg);
        }
        if (v.nisse() != null) {
            String oppdrag = input.get("oppdrag") instanceof String s ? s : "";
            Hendelser.skriv("oppdrag", "agent", agent, "til", v.nisse(), "verktoy", kall.name(), "tekst", Hendelser.kutt(oppdrag, 300));
        }
        try {
            Object resultat = v.kjør().kjør(new Inndata(input));
            String tekst = resultat instanceof String s ? s : Json.pent(resultat);
            if (v.nisse() == null) Hendelser.skriv("verktoy", "agent", agent, "verktoy", kall.name(), "input", inndata, "feil", false);
            logg.skriv("  ✓ " + kall.name() + ": " + tekst.length() + " tegn tilbake", Agent::grønn);
            return ContentBlockParam.ofToolResult(ToolResultBlockParam.builder().toolUseId(kall.id()).content(tekst).build());
        } catch (Exception e) {
            // Modellen får feilen tilbake og kan prøve på nytt.
            if (v.nisse() == null) Hendelser.skriv("verktoy", "agent", agent, "verktoy", kall.name(), "input", inndata, "feil", true);
            return feil(kall, e.getMessage() != null ? e.getMessage() : e.toString(), logg);
        }
    }

    private static ContentBlockParam feil(ToolUseBlock kall, String melding, Logg logg) {
        logg.skriv("  ✖ " + kall.name() + ": " + melding, Agent::oransje);
        return ContentBlockParam.ofToolResult(
                ToolResultBlockParam.builder().toolUseId(kall.id()).content(melding).isError(true).build());
    }

    // ── Logg ──
    // Hver agent får sin farge og sitt innrykk, så overleveringene synes:
    //   🎅 verksmesteren → spor_kalendernissen
    //     📅 kalendernissen → les_kalender

    private static final int[] FARGER = {208, 39, 141, 70, 214, 45, 170, 118};

    static String grå(String t) {
        return "\u001b[90m" + t + "\u001b[0m";
    }

    static String oransje(String t) {
        return "\u001b[38;5;208m" + t + "\u001b[0m";
    }

    static String grønn(String t) {
        return "\u001b[32m" + t + "\u001b[0m";
    }

    private record Logg(String merke) {
        Logg(String navn, String ikon, int nivå) {
            this("  ".repeat(nivå) + "\u001b[38;5;" + FARGER[navn.codePoints().sum() % FARGER.length] + "m" + ikon + " " + navn + "\u001b[0m");
        }

        void skriv(String tekst) {
            skriv(tekst, t -> t);
        }

        void skriv(String tekst, UnaryOperator<String> stil) {
            StringBuilder sb = new StringBuilder();
            for (String linje : tekst.split("\n", -1)) sb.append(merke).append(' ').append(stil.apply(linje)).append('\n');
            System.out.print(sb);
            System.out.flush();
        }
    }

    static String tall(long n) {
        return Long.toString(n).replaceAll("\\B(?=(\\d{3})+(?!\\d))", " ");
    }

    static String kort(String tekst, int maks) {
        String t = tekst == null ? "" : tekst;
        return t.length() > maks ? t.substring(0, maks) + " … (" + t.length() + " tegn)" : t;
    }
}
