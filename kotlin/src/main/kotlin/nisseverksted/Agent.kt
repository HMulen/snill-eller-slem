// Agentløkken. Hele «agent-greia» er dette: spør modellen, kjør verktøyene
// den ber om, send resultatene tilbake, gjenta til den er ferdig.
// En nisse er bare en agent som kjører den samme løkken på oppdrag fra en annen.
package nisseverksted

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.MessageParam
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.ToolResultBlockParam
import com.anthropic.models.messages.ToolUnion
import com.anthropic.models.messages.ToolUseBlock
import java.util.concurrent.atomic.AtomicLong
import kotlin.jvm.optionals.getOrNull

val MODELL: String = Miljo.hent("MODELL", "claude-sonnet-5-5")

// Stopper en agent som går i ring før den brenner opp kostnadstaket.
// Gjelder per agent: verksmesteren og hver nisse har hver sine runder.
val MAX_ITERASJONER: Int = Miljo.hent("MAX_ITERASJONER", "10").toInt()

// Verksmesteren er nivå 0, nissene nivå 1. Nisser som setter ut jobb til egne
// nisser er nivå 2. Dypere enn det blir det fort nisser som kaller hverandre i ring.
const val MAX_DYBDE = 2

// Holder rede på hvor dypt vi er og hvem som ga oppdraget, så nissene får
// riktig innrykk i loggen uten at hvert verktøy må sende det videre. Arves av
// nye tråder, så det virker også når nissene kjører samtidig.
private val dybde = object : InheritableThreadLocal<Int>() {
    override fun initialValue() = -1
}
private val forelder = InheritableThreadLocal<String?>()

/**
 * Tokenforbruket for hele kjøringen, alle agentene til sammen. Skrives ut når
 * verksmesteren er ferdig, så dere ser hva flere nisser koster.
 */
object forbruk {
    val kall = AtomicLong()
    val inn = AtomicLong()
    val ut = AtomicLong()
}

/** stoppet er null, "refusal", "max_tokens" eller "max_iterasjoner". */
data class Svar(val tekst: String, val stoppet: String?, val runder: Int)

private var klient: AnthropicClient? = null

@Synchronized
fun hentKlient(): AnthropicClient {
    val nøkkel = Miljo.hent("ANTHROPIC_API_KEY")
        ?: throw IllegalStateException("Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.")
    return klient ?: AnthropicOkHttpClient.builder().fromEnv().apiKey(nøkkel)
        .apply { Miljo.hent("ANTHROPIC_BASE_URL")?.let { baseUrl(it) } }
        .build()
        .also { klient = it }
}

fun kjørAgent(oppsett: Oppsett, oppgave: String): Svar {
    val nivå = dybde.get() + 1
    val fra = forelder.get()
    val navn = oppsett.navn
    if (nivå == 0) Hendelser.nyFil()
    try {
        if (nivå > MAX_DYBDE) {
            throw IllegalStateException("${oppsett.navn} er for dypt nede (nivå $nivå, maks $MAX_DYBDE). La verksmesteren fordele jobben i stedet.")
        }
        Hendelser.skriv("start", "agent" to navn, "ikon" to (oppsett.ikon ?: "🤖"), "niva" to nivå, "forelder" to fra, "tekst" to Hendelser.kutt(oppgave, 300))
        val svar = løkke(oppsett, oppgave, nivå, fra)
        if (nivå == 0) {
            println(grå("\n🎄 ${forbruk.kall.get()} kall til modellen, ${tall(forbruk.inn.get())} tokens inn, ${tall(forbruk.ut.get())} ut"))
            Hendelser.skriv(
                "ferdig", "agent" to navn, "tekst" to Hendelser.kutt(svar.tekst, 600), "stoppet" to svar.stoppet,
                "kall" to forbruk.kall.get(), "inn" to forbruk.inn.get(), "ut" to forbruk.ut.get(),
            )
        } else {
            Hendelser.skriv("svar", "agent" to navn, "til" to fra, "tekst" to Hendelser.kutt(svar.tekst, 300), "stoppet" to svar.stoppet)
        }
        return svar
    } catch (e: RuntimeException) {
        // Krasjet agenten, skal visningen likevel få vite at den er ferdig.
        val melding = e.message ?: e.toString()
        if (nivå == 0) {
            Hendelser.skriv(
                "ferdig", "agent" to navn, "tekst" to Hendelser.kutt(melding, 600), "stoppet" to "feil",
                "kall" to forbruk.kall.get(), "inn" to forbruk.inn.get(), "ut" to forbruk.ut.get(),
            )
        } else {
            Hendelser.skriv("svar", "agent" to navn, "til" to fra, "tekst" to Hendelser.kutt(melding, 300), "stoppet" to "feil")
        }
        throw e
    }
}

private fun løkke(oppsett: Oppsett, oppgave: String, nivå: Int, fra: String?): Svar {
    val logg = Logg(oppsett.navn, oppsett.ikon ?: "🤖", nivå)

    // Bare verktøy med en kjør-funksjon sendes til modellen. Stubbene blir med
    // av seg selv når dere implementerer dem.
    val etterNavn = oppsett.verktøy.filter { it.kjør != null }.associateBy { it.navn }
    val tools = etterNavn.values.map { ToolUnion.ofTool(it.tilTool()) }

    if (nivå > 0) logg.skriv("📨 ${kort(oppgave, 500)}", ::grå)
    val messages = mutableListOf(MessageParam.ofUser(oppgave))
    var sisteTekst = ""

    for (runde in 1..MAX_ITERASJONER) {
        val params = MessageCreateParams.builder()
            .model(MODELL)
            .maxTokens(16000L)
            .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.MEDIUM).build())
            .tools(tools)
            .messages(messages)
        oppsett.system?.let { params.system(it) }
        val svar = hentKlient().messages().create(params.build())

        messages += svar.toParam()
        val bruk = svar.usage()
        val inn = bruk.inputTokens() + (bruk.cacheCreationInputTokens().getOrNull() ?: 0) + (bruk.cacheReadInputTokens().getOrNull() ?: 0)
        forbruk.kall.incrementAndGet()
        forbruk.inn.addAndGet(inn)
        forbruk.ut.addAndGet(bruk.outputTokens())
        Hendelser.skriv("tenker", "agent" to oppsett.navn, "runde" to runde, "inn" to inn, "ut" to bruk.outputTokens())

        val stopp = svar.stopReason().getOrNull()?.toString() ?: ""
        val tekst = svar.content().mapNotNull { it.text().getOrNull()?.text() }.joinToString("\n").trim()
        if (tekst.isNotEmpty()) {
            sisteTekst = tekst
            // Det verksmesteren svarer til slutt, vises i sin helhet. Alt annet er
            // mellomregning og vises dempet, så loggen er til å følge med på.
            val ferdig = stopp != "tool_use"
            if (ferdig && nivå == 0) logg.skriv(tekst)
            else logg.skriv(if (ferdig) kort(tekst, 600) else tekst, ::grå)
        }

        when (stopp) {
            "end_turn" -> return Svar(sisteTekst, null, runde)
            "refusal" -> {
                val grunn = svar.stopDetails().getOrNull()?.category()?.getOrNull()?.toString() ?: "ukjent grunn"
                logg.skriv("✖ Modellen avslo ($grunn).", ::oransje)
                return Svar(sisteTekst, "refusal", runde)
            }
            "max_tokens" -> {
                logg.skriv("✖ Svaret ble kuttet (max_tokens).", ::oransje)
                return Svar(sisteTekst, "max_tokens", runde)
            }
        }

        // Modellen kan be om flere verktøy samtidig. De kjøres ett og ett, og alle
        // resultatene må tilbake i én og samme melding.
        val resultater = svar.content().mapNotNull { it.toolUse().getOrNull() }.map { kall ->
            @Suppress("UNCHECKED_CAST")
            val input = kall._input().convert(Map::class.java) as Map<String, Any?>? ?: emptyMap()
            logg.skriv(oransje("→ ${kall.name()}") + grå(" ${kort(Json.kompakt(input), 200)}"))
            dybde.set(nivå)
            forelder.set(oppsett.navn)
            try {
                kjørVerktøy(etterNavn, kall, input, logg, oppsett.navn)
            } finally {
                dybde.set(nivå - 1)
                forelder.set(fra)
            }
        }
        messages += MessageParam.ofUserOfContentBlockParams(resultater)
    }

    logg.skriv("✖ Stoppet etter $MAX_ITERASJONER runder (MAX_ITERASJONER).", ::oransje)
    return Svar(sisteTekst, "max_iterasjoner", MAX_ITERASJONER)
}

// agent er den som kaller verktøyet. Er verktøyet en nisse, blir det et oppdrag
// i hendelsesfilen. Nissen skriver selv når den starter og svarer.
private fun kjørVerktøy(etterNavn: Map<String, Verktoy>, kall: ToolUseBlock, input: Map<String, Any?>, logg: Logg, agent: String): ContentBlockParam {
    val v = etterNavn[kall.name()]
    val verktøyHendelse = { feil: Boolean ->
        Hendelser.skriv("verktoy", "agent" to agent, "verktoy" to kall.name(), "input" to Hendelser.kutt(Json.kompakt(input), 200), "feil" to feil)
    }
    if (v == null) {
        verktøyHendelse(true)
        return feil(kall, "Ukjent verktøy «${kall.name()}». Gyldige: ${etterNavn.keys.joinToString(", ")}", logg)
    }
    if (v.nisse != null) {
        val oppdrag = input["oppdrag"] as? String ?: ""
        Hendelser.skriv("oppdrag", "agent" to agent, "til" to v.nisse, "verktoy" to kall.name(), "tekst" to Hendelser.kutt(oppdrag, 300))
    }
    return try {
        val resultat = v.kjør!!(Inndata(input))
        val tekst = resultat as? String ?: Json.pent(resultat)
        if (v.nisse == null) verktøyHendelse(false)
        logg.skriv("  ✓ ${kall.name()}: ${tekst.length} tegn tilbake", ::grønn)
        ContentBlockParam.ofToolResult(ToolResultBlockParam.builder().toolUseId(kall.id()).content(tekst).build())
    } catch (e: Exception) {
        // Modellen får feilen tilbake og kan prøve på nytt.
        if (v.nisse == null) verktøyHendelse(true)
        feil(kall, e.message ?: e.toString(), logg)
    }
}

private fun feil(kall: ToolUseBlock, melding: String, logg: Logg): ContentBlockParam {
    logg.skriv("  ✖ ${kall.name()}: $melding", ::oransje)
    return ContentBlockParam.ofToolResult(ToolResultBlockParam.builder().toolUseId(kall.id()).content(melding).isError(true).build())
}

// ── Logg ──
// Hver agent får sin farge og sitt innrykk, så overleveringene synes:
//   🎅 verksmesteren → spor_kalendernissen
//     📅 kalendernissen → les_kalender

private val FARGER = intArrayOf(208, 39, 141, 70, 214, 45, 170, 118)

internal fun grå(t: String) = "\u001b[90m$t\u001b[0m"
internal fun oransje(t: String) = "\u001b[38;5;208m$t\u001b[0m"
internal fun grønn(t: String) = "\u001b[32m$t\u001b[0m"

private class Logg(navn: String, ikon: String, nivå: Int) {
    private val merke = "${"  ".repeat(nivå)}\u001b[38;5;${FARGER[navn.codePoints().sum() % FARGER.size]}m$ikon $navn\u001b[0m"

    fun skriv(tekst: String, stil: (String) -> String = { it }) {
        print(tekst.split("\n").joinToString("") { "$merke ${stil(it)}\n" })
        System.out.flush()
    }
}

internal fun tall(n: Long) = n.toString().replace(Regex("\\B(?=(\\d{3})+(?!\\d))"), " ")

internal fun kort(tekst: String?, maks: Int): String {
    val t = tekst ?: ""
    return if (t.length > maks) "${t.substring(0, maks)} … (${t.length} tegn)" else t
}
