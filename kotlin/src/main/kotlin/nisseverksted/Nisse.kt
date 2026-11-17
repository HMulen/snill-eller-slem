// En nisse er en agent med egen jobb, egen system-prompt og egne verktøy.
// For verksmesteren ser den ut som et helt vanlig verktøy: den sender et
// oppdrag og får tekst tilbake. At nissen kjører sin egen løkke imens, merker
// verksmesteren ikke noe til.
package nisseverksted

private const val SKJEMA = """
{
  "type": "object",
  "properties": {
    "oppdrag": {
      "type": "string",
      "description": "Hele oppdraget, med alt nissen trenger å vite. Nissen har ikke sett noe av det du har sett, så ta med navn, perioder, hva du vil ha tilbake og i hvilken form."
    }
  },
  "required": ["oppdrag"]
}"""

/**
 * verktøynavn: det verksmesteren kaller, ASCII (spor_kalendernissen).
 * beskrivelse: det verksmesteren leser når den velger nisse. Skriv hva nissen
 *   kan og hva den trenger å få vite.
 * oppsett: navn, ikon, system og verktøy, der ikon er valgfritt. Uten system
 *   er nissen en stub, og da sendes den ikke til modellen, akkurat som verktøy
 *   med kjør = null.
 */
fun nisse(verktøynavn: String, beskrivelse: String, oppsett: Oppsett): Verktoy {
    val medIkon = if (oppsett.ikon != null) oppsett else oppsett.copy(ikon = "🧝")
    val kjør = { inn: Inndata ->
        val svar = kjørAgent(medIkon, inn.tekst("oppdrag") ?: "")
        // Verksmesteren må få vite at nissen ikke ble ferdig, ellers tror den
        // at et halvt svar er hele svaret.
        if (svar.stoppet != null) {
            "${svar.tekst.ifEmpty { "(ingen tekst)" }}\n\n[${oppsett.navn} ble ikke ferdig: ${svar.stoppet}. Svaret over kan være ufullstendig.]"
        } else {
            svar.tekst.ifEmpty { "[${oppsett.navn} svarte ikke med tekst]" }
        }
    }
    return Verktoy(verktøynavn, beskrivelse, SKJEMA, if (oppsett.system != null) kjør else null).also { it.nisse = oppsett.navn }
}
