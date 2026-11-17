package nisseverksted;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import java.util.List;
import java.util.Map;

/**
 * Et verktøy er en definisjon (det modellen ser) og en kjør-funksjon (det som
 * faktisk skjer). Skjemaet er JSON Schema for argumentene, skrevet som tekst.
 * kjør = null betyr stub, og da sendes verktøyet ikke til modellen.
 *
 * kjør får argumentene fra modellen og returnerer en String, eller noe som blir
 * JSON (Map, List, tall). Kaster den en exception, får modellen feilmeldingen
 * tilbake og kan prøve igjen.
 *
 * nisse er navnet på nissen når verktøyet er en nisse (se Nisse.nisse), ellers
 * null. Da viser verkstedvisningen et oppdrag i stedet for et verktøykall.
 */
public record Verktoy(String navn, String beskrivelse, String skjema, Kjor kjør, String nisse) {

    @FunctionalInterface
    public interface Kjor {
        Object kjør(Inndata inn) throws Exception;
    }

    /** Uten argumenter. */
    public static final String INGEN_ARGUMENTER = """
            { "type": "object", "properties": {} }""";

    public Verktoy {
        Json.fraTekst(skjema); // Feil i skjemaet skal synes med en gang, ikke midt i kjøringen.
    }

    /** Et vanlig verktøy, ikke en nisse. */
    public Verktoy(String navn, String beskrivelse, String skjema, Kjor kjør) {
        this(navn, beskrivelse, skjema, kjør, null);
    }

    /** Slik modellen ser verktøyet. */
    Tool tilTool() {
        Map<String, Object> s = Json.fraTekst(skjema);
        Tool.InputSchema.Builder input = Tool.InputSchema.builder();
        if (s.get("properties") instanceof Map<?, ?> egenskaper) {
            Tool.InputSchema.Properties.Builder p = Tool.InputSchema.Properties.builder();
            egenskaper.forEach((navn, def) -> p.putAdditionalProperty(String.valueOf(navn), JsonValue.from(def)));
            input.properties(p.build());
        }
        if (s.get("required") instanceof List<?> påkrevd) input.required(påkrevd.stream().map(String::valueOf).toList());
        return Tool.builder().name(navn).description(beskrivelse).inputSchema(input.build()).build();
    }
}
