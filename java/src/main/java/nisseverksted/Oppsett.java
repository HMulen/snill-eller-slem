package nisseverksted;

import java.util.List;

/**
 * Oppsettet til en agent: navn og ikon i loggen, system-prompten og verktøyene.
 * Uten system er en nisse en stub, og da sendes den ikke til modellen.
 */
public record Oppsett(String navn, String ikon, String system, List<Verktoy> verktøy) {

    public Oppsett {
        verktøy = verktøy == null ? List.of() : List.copyOf(verktøy);
    }

    /** Samme agent med en annen system-prompt. */
    public Oppsett medSystem(String nySystem) {
        return new Oppsett(navn, ikon, nySystem, verktøy);
    }

    /** Samme agent med andre verktøy. */
    public Oppsett medVerktøy(List<Verktoy> nyeVerktøy) {
        return new Oppsett(navn, ikon, system, nyeVerktøy);
    }
}
