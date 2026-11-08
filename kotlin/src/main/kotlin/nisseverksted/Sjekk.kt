// ./gradlew sjekk: ett kort kall som viser at nøkkelen og modellen virker,
// eller sier hva som er galt. Kjør den før start, ikke etter.
package nisseverksted

import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import kotlin.jvm.optionals.getOrNull
import kotlin.system.exitProcess

private val adresse = Miljo.hent("ANTHROPIC_BASE_URL", "https://api.anthropic.com")

fun main() {
    println("Modell:  $MODELL")
    println("Adresse: $adresse")

    try {
        val svar = hentKlient().messages().create(
            MessageCreateParams.builder()
                .model(MODELL)
                .maxTokens(1000L)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                .addUserMessage("Svar med ett ord: ok")
                .build(),
        )
        val tekst = svar.content().firstNotNullOfOrNull { it.text().getOrNull()?.text() }?.trim() ?: ""
        println("\n✓ Det virker. Modellen svarte «$tekst». God jul i verkstedet.")
        exitProcess(0)
    } catch (e: Exception) {
        System.err.println("\n✖ ${forklar(e)}")
        exitProcess(1)
    }
}

private fun forklar(e: Exception): String = when (e) {
    is UnauthorizedException -> "Nøkkelen ble avvist (401). Sjekk at hele nøkkelen er limt inn i .env, uten mellomrom eller anførselstegn."
    is PermissionDeniedException -> "Nøkkelen har ikke tilgang (403): ${e.message}"
    is NotFoundException -> "Fant ikke modellen «$MODELL» (404). Sett MODELL i .env til en modell nøkkelen har tilgang til."
    is RateLimitException -> "For mange kall eller kostnadstaket er nådd (429). Vent litt, eller si fra til arrangørene."
    is AnthropicIoException -> "Kom ikke fram til $adresse. Sjekk nettet, VPN og eventuell proxy."
    is AnthropicServiceException -> "API-et svarte ${e.statusCode()}: ${e.message}"
    else -> e.message ?: e.toString()
}
