package nisseverksted;

/**
 * En nisse er en agent med egen jobb, egen system-prompt og egne verktøy.
 * For verksmesteren ser den ut som et helt vanlig verktøy: den sender et
 * oppdrag og får tekst tilbake. At nissen kjører sin egen løkke imens, merker
 * verksmesteren ikke noe til.
 */
public final class Nisse {
    private Nisse() {}

    private static final String SKJEMA = """
            {
              "type": "object",
              "properties": {
                "oppdrag": {
                  "type": "string",
                  "description": "Hele oppdraget, med alt nissen trenger å vite. Nissen har ikke sett noe av det du har sett, så ta med navn, perioder, hva du vil ha tilbake og i hvilken form."
                }
              },
              "required": ["oppdrag"]
            }""";

    /**
     * @param verktøynavn det verksmesteren kaller, ASCII (spor_kalendernissen).
     * @param beskrivelse det verksmesteren leser når den velger nisse. Skriv hva nissen
     *     kan og hva den trenger å få vite.
     * @param oppsett navn, ikon, system og verktøy, der ikon kan være null. Uten system
     *     er nissen en stub, og da sendes den ikke til modellen, akkurat som verktøy
     *     med kjør = null.
     */
    public static Verktoy nisse(String verktøynavn, String beskrivelse, Oppsett oppsett) {
        Oppsett medIkon = oppsett.ikon() != null ? oppsett : new Oppsett(oppsett.navn(), "🧝", oppsett.system(), oppsett.verktøy());
        Verktoy.Kjor kjør = inn -> {
            Agent.Svar svar = Agent.kjørAgent(medIkon, inn.tekst("oppdrag", ""));
            String tekst = svar.tekst().isEmpty() ? null : svar.tekst();
            // Verksmesteren må få vite at nissen ikke ble ferdig, ellers tror den
            // at et halvt svar er hele svaret.
            if (svar.stoppet() != null) {
                return (tekst != null ? tekst : "(ingen tekst)") + "\n\n[" + oppsett.navn() + " ble ikke ferdig: " + svar.stoppet() + ". Svaret over kan være ufullstendig.]";
            }
            return tekst != null ? tekst : "[" + oppsett.navn() + " svarte ikke med tekst]";
        };
        return new Verktoy(verktøynavn, beskrivelse, SKJEMA, oppsett.system() != null ? kjør : null, oppsett.navn());
    }
}
