// Hendelsesfilen. Alt agentene gjør, skrives også som én linje per hendelse til
// logg/verksted.js i roten av repoet:
//
//   verksted({"n":1,"ms":0,"type":"start","agent":"verksmesteren",...});
//
// verkstedet.html leser filen hvert sekund og viser verkstedet mens det jobber:
// hvem som jobber, oppdrag som går mellom nissene, og tokens. Filen startes på
// nytt hver gang verksmesteren starter. VERKSTED_LOGG=0 i .env slår det av.
// Skrivingen skal aldri stoppe agenten, så feil her ignoreres.
package nisseverksted

import java.nio.file.Files
import java.nio.file.StandardOpenOption

internal object Hendelser {
    private val fil = Miljo.ROT.resolve("logg").resolve("verksted.js")

    private var n = 0L
    private var start = System.nanoTime()

    private fun av() = Miljo.hent("VERKSTED_LOGG")?.trim() == "0"

    /** Når verksmesteren starter: tom fil, løpenummer og klokke fra null. */
    @Synchronized
    fun nyFil() {
        n = 0
        start = System.nanoTime()
        try {
            if (av()) return
            Files.createDirectories(fil.parent)
            Files.writeString(fil, "")
        } catch (e: Exception) {
            // Ingen fil, ingen visning. Agenten kjører som før.
        }
    }

    /** Feltene skrives i den rekkefølgen de står, likt i alle fem språk: skriv("svar", "agent" to navn, ...). */
    @Synchronized
    fun skriv(type: String, vararg felt: Pair<String, Any?>) {
        try {
            if (av()) return
            val linje = linkedMapOf<String, Any?>("n" to ++n, "ms" to (System.nanoTime() - start) / 1_000_000, "type" to type)
            linje.putAll(felt)
            Files.writeString(fil, "verksted(${Json.kompakt(linje)});\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND)
        } catch (e: Exception) {
            // Som over.
        }
    }

    /** Kutter til høyst maks tegn (kodepunkter, så alle språkene teller likt). */
    fun kutt(tekst: String?, maks: Int): String {
        val t = tekst ?: ""
        if (t.codePointCount(0, t.length) <= maks) return t
        return t.substring(0, t.offsetByCodePoints(0, maks - 1)) + "…"
    }
}
