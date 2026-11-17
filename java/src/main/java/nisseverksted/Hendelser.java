package nisseverksted;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

/**
 * Hendelsesfilen. Alt agentene gjør, skrives også som én linje per hendelse til
 * logg/verksted.js i roten av repoet:
 *
 * <pre>verksted({"n":1,"ms":0,"type":"start","agent":"verksmesteren",...});</pre>
 *
 * verkstedet.html leser filen hvert sekund og viser verkstedet mens det jobber:
 * hvem som jobber, oppdrag som går mellom nissene, og tokens. Filen startes på
 * nytt hver gang verksmesteren starter. VERKSTED_LOGG=0 i .env slår det av.
 * Skrivingen skal aldri stoppe agenten, så feil her ignoreres.
 */
final class Hendelser {
    private Hendelser() {}

    private static final Path FIL = Miljo.ROT.resolve("logg").resolve("verksted.js");

    private static long n = 0;
    private static long start = System.nanoTime();

    private static boolean av() {
        String verdi = Miljo.hent("VERKSTED_LOGG");
        return verdi != null && verdi.strip().equals("0");
    }

    /** Når verksmesteren starter: tom fil, løpenummer og klokke fra null. */
    static synchronized void nyFil() {
        n = 0;
        start = System.nanoTime();
        try {
            if (av()) return;
            Files.createDirectories(FIL.getParent());
            Files.writeString(FIL, "", StandardCharsets.UTF_8);
        } catch (Exception e) {
            // Ingen fil, ingen visning. Agenten kjører som før.
        }
    }

    /** Feltene skrives i den rekkefølgen de står, likt i alle fem språk: skriv("svar", "agent", navn, ...). */
    static synchronized void skriv(String type, Object... felt) {
        try {
            if (av()) return;
            Map<String, Object> linje = Json.obj("n", ++n, "ms", (System.nanoTime() - start) / 1_000_000, "type", type);
            linje.putAll(Json.obj(felt));
            Files.writeString(FIL, "verksted(" + Json.kompakt(linje) + ");\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception e) {
            // Som over.
        }
    }

    /** Kutter til høyst maks tegn (kodepunkter, så alle språkene teller likt). */
    static String kutt(String tekst, int maks) {
        String t = tekst == null ? "" : tekst;
        if (t.codePointCount(0, t.length()) <= maks) return t;
        return t.substring(0, t.offsetByCodePoints(0, maks - 1)) + "…";
    }
}
