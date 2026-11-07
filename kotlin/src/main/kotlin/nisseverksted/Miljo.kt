package nisseverksted

import java.nio.file.Files
import java.nio.file.Path

/**
 * Miljøet: .env i roten av repoet, felles for node/, python/, java/ og kotlin/.
 * JVM-en leser ikke .env av seg selv, så det gjøres her. Det som alt står i
 * miljøet, vinner.
 */
object Miljo {
    /** Roten av repoet, der data/ og .env ligger. */
    val ROT: Path = finnRot()

    private val fraFil: Map<String, String> = lesEnv(ROT.resolve(".env"))

    /** Verdien fra miljøet eller .env, eller null. Tom verdi regnes som ingen verdi. */
    fun hent(nøkkel: String): String? = (System.getenv(nøkkel) ?: fraFil[nøkkel])?.ifEmpty { null }

    fun hent(nøkkel: String, standard: String): String = hent(nøkkel) ?: standard

    // Gradle kjører fra kotlin/, en IDE gjerne fra roten. Begge skal virke.
    private fun finnRot(): Path {
        val her = Path.of("").toAbsolutePath()
        return generateSequence(her) { it.parent }.firstOrNull { Files.isDirectory(it.resolve("data")) }
            ?: her.parent ?: her
    }

    private fun lesEnv(fil: Path): Map<String, String> {
        if (!Files.exists(fil)) return emptyMap()
        return Files.readAllLines(fil)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && "=" in it }
            .associate { linje ->
                val verdi = linje.substringAfter("=").trim()
                val utenFnutter = if (verdi.length >= 2 && (verdi.first() == '"' && verdi.last() == '"' || verdi.first() == '\'' && verdi.last() == '\'')) {
                    verdi.substring(1, verdi.length - 1)
                } else {
                    verdi
                }
                linje.substringBefore("=").trim() to utenFnutter
            }
    }
}
