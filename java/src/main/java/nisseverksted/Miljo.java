package nisseverksted;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Miljøet: .env i roten av repoet, felles for node/, python/, java/ og kotlin/.
 * Java leser ikke .env av seg selv, så det gjøres her. Det som alt står i
 * miljøet, vinner.
 */
public final class Miljo {
    private Miljo() {}

    /** Roten av repoet, der data/ og .env ligger. */
    public static final Path ROT = finnRot();

    private static final Map<String, String> FRA_FIL = lesEnv(ROT.resolve(".env"));

    /** Verdien fra miljøet eller .env, eller null. Tom verdi regnes som ingen verdi. */
    public static String hent(String nøkkel) {
        String verdi = System.getenv(nøkkel);
        if (verdi == null) verdi = FRA_FIL.get(nøkkel);
        return verdi == null || verdi.isEmpty() ? null : verdi;
    }

    public static String hent(String nøkkel, String standard) {
        String verdi = hent(nøkkel);
        return verdi != null ? verdi : standard;
    }

    // Gradle kjører fra java/, en IDE gjerne fra roten. Begge skal virke.
    private static Path finnRot() {
        Path her = Path.of("").toAbsolutePath();
        for (Path p = her; p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("data"))) return p;
        }
        return her.getParent() != null ? her.getParent() : her;
    }

    private static Map<String, String> lesEnv(Path fil) {
        Map<String, String> verdier = new HashMap<>();
        if (!Files.exists(fil)) return verdier;
        try {
            for (String linje : Files.readAllLines(fil)) {
                linje = linje.strip();
                int i = linje.indexOf('=');
                if (linje.isEmpty() || linje.startsWith("#") || i < 0) continue;
                String verdi = linje.substring(i + 1).strip();
                if (verdi.length() >= 2 && (verdi.startsWith("\"") && verdi.endsWith("\"") || verdi.startsWith("'") && verdi.endsWith("'"))) {
                    verdi = verdi.substring(1, verdi.length() - 1);
                }
                verdier.put(linje.substring(0, i).strip(), verdi);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Kunne ikke lese " + fil + ": " + e.getMessage(), e);
        }
        return verdier;
    }
}
