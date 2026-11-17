package nisseverksted

import com.anthropic.core.JsonValue
import com.anthropic.models.messages.Tool

/**
 * Et verktøy er en definisjon (det modellen ser) og en kjør-funksjon (det som
 * faktisk skjer). Skjemaet er JSON Schema for argumentene, skrevet som tekst.
 * kjør = null betyr stub, og da sendes verktøyet ikke til modellen.
 *
 * kjør får argumentene fra modellen og returnerer en String, eller noe som blir
 * JSON (Map, List, tall). Kaster den en exception, får modellen feilmeldingen
 * tilbake og kan prøve igjen.
 *
 * nisse er navnet på nissen når verktøyet er en nisse (se nisse()), ellers null.
 * Da viser verkstedvisningen et oppdrag i stedet for et verktøykall.
 */
class Verktoy(
    val navn: String,
    val beskrivelse: String,
    val skjema: String,
    val kjør: ((Inndata) -> Any?)? = null,
) {
    /** Navnet på nissen når verktøyet er en nisse. Settes av nisse(). */
    var nisse: String? = null
        internal set

    init {
        Json.fraTekst<Any?>(skjema) // Feil i skjemaet skal synes med en gang, ikke midt i kjøringen.
    }

    /** Slik modellen ser verktøyet. */
    internal fun tilTool(): Tool {
        val s: Map<String, Any?> = Json.fraTekst(skjema)
        val input = Tool.InputSchema.builder()
        (s["properties"] as? Map<*, *>)?.let { egenskaper ->
            val p = Tool.InputSchema.Properties.builder()
            egenskaper.forEach { (navn, def) -> p.putAdditionalProperty(navn.toString(), JsonValue.from(def)) }
            input.properties(p.build())
        }
        (s["required"] as? List<*>)?.let { påkrevd -> input.required(påkrevd.map { it.toString() }) }
        return Tool.builder().name(navn).description(beskrivelse).inputSchema(input.build()).build()
    }

    companion object {
        /** Uten argumenter. */
        const val INGEN_ARGUMENTER = """{ "type": "object", "properties": {} }"""
    }
}
