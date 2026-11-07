// Verktøyene nissene i kodegjennomgangen har. Et verktøy er en definisjon (det
// modellen ser) og en kjør-funksjon (det som faktisk skjer).
// kjør = null betyr stub, og da sendes verktøyet ikke til modellen.
package nisseverksted

import java.nio.file.Files
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name

val DATA = Miljo.ROT.resolve("data")
// Kodeprosjektet slik det var før pull requesten. les_fil og finn_bruk leser herfra.
val REPO = DATA.resolve("repo")

fun lesTekst(vararg deler: String): String = Files.readString(DATA.resolve(deler.joinToString("/")))

// Hver pull request ligger i data/pr/<nummer>/. Uten nummer gjelder det #212.
const val STANDARD_PR = "212"

fun finnPr(pr: String?): String {
    if (pr.isNullOrEmpty()) return STANDARD_PR
    val alle = DATA.resolve("pr").listDirectoryEntries().map { it.name }.filter { it.matches(Regex("""\d+""")) }.sortedBy { it.toInt() }
    val s = pr.trim().removePrefix("#")
    if (s in alle) return s
    throw IllegalArgumentException("Fant ikke PR «$pr». Pull requestene er: ${alle.joinToString(", ") { "#$it" }}")
}

/** Én fil i diffen. */
class DiffFil(val fil: String) {
    var status = "endret"
    var lagtTil = 0
    var fjernet = 0
    val linjer = mutableListOf<String>()
    var iHunk = false
}

private val HUNK = Regex("""^@@ -\d+(?:,\d+)? \+(\d+)(?:,\d+)? @@""")

// Deler diffen opp per fil og setter linjenummeret i filen etter endringen foran
// hver linje, så nissene kan oppgi funn med fil og linje uten å regne selv.
//   +  16 | const d = ...     lagt til, linje 16 etter endringen
//   -     | const x = ...     fjernet, finnes ikke etter endringen
//      17 | ...               uendret
fun lesDiffen(nr: String): List<DiffFil> {
    val tekst = lesTekst("pr", nr, "endring.diff").removeSuffix("\n")
    val filer = mutableListOf<DiffFil>()
    var fil: DiffFil? = null
    var ny = 0
    fun vis(merke: String, nr: String, resten: String) = "$merke$nr |${if (resten.isNotEmpty()) " $resten" else ""}"
    for (linje in tekst.split("\n")) {
        if (linje.startsWith("diff --git ")) {
            fil = DiffFil(linje.substring(linje.lastIndexOf(" b/") + 3)).also { it.linjer += linje; filer += it }
            continue
        }
        val f = fil ?: continue
        val hode = HUNK.find(linje)
        if (hode != null) {
            ny = hode.groupValues[1].toInt()
            f.iHunk = true
            f.linjer += linje
            continue
        }
        if (!f.iHunk) {
            if (linje.startsWith("new file mode")) f.status = "ny"
            if (linje.startsWith("deleted file mode")) f.status = "slettet"
            f.linjer += linje
            continue
        }
        val resten = linje.drop(1)
        when (linje.take(1)) {
            "+" -> {
                f.lagtTil++
                f.linjer += vis("+", (ny++).toString().padStart(4), resten)
            }
            "-" -> {
                f.fjernet++
                f.linjer += vis("-", "    ", resten)
            }
            " ", "" -> f.linjer += vis(" ", (ny++).toString().padStart(4), resten)
            else -> f.linjer += linje // «\ No newline at end of file»
        }
    }
    return filer
}

// Godtar hele stien (src/ruter/onsker.js) eller slutten av den (onsker.js).
fun finnDiffFil(filer: List<DiffFil>, søk: String): DiffFil {
    val s = søk.trim().removePrefix("./")
    val treff = filer.filter { it.fil == s }.ifEmpty { filer.filter { it.fil.endsWith("/$s") } }
    if (treff.size == 1) return treff[0]
    if (treff.isEmpty()) {
        throw IllegalArgumentException("Filen «$søk» er ikke endret i pull requesten. Endrede filer: ${filer.joinToString(", ") { it.fil }}")
    }
    throw IllegalArgumentException("«$søk» matcher flere filer: ${treff.joinToString(", ") { it.fil }}. Bruk hele stien.")
}

val lesPr = Verktoy(
    navn = "les_pr",
    beskrivelse = "Leser en pull request: tittel, forfatter og beskrivelsen av hva den gjør, pluss listen over endrede filer " +
        "(status ny eller endret, og antall linjer lagt til og fjernet). Beskrivelsen er det forfatteren sier, ikke nødvendigvis det koden gjør. Uten pr: #212. Et nummer som ikke finnes, gir listen over pull requestene.",
    skjema = """
    {
      "type": "object",
      "properties": {
        "pr": { "type": "number", "description": "Nummeret på pull requesten, f.eks. 213. Utelat for #212." }
      }
    }""",
) { inn ->
    val nr = finnPr(inn.tekst("pr"))
    mapOf(
        "beskrivelse" to lesTekst("pr", nr, "beskrivelse.md"),
        "filer" to lesDiffen(nr).map { mapOf("fil" to it.fil, "status" to it.status, "lagt_til" to it.lagtTil, "fjernet" to it.fjernet) },
    )
}

val lesDiff = Verktoy(
    navn = "les_diff",
    beskrivelse = "Leser endringene i en pull request som unified diff. Uten fil: hele diffen. Med fil (hele stien eller filnavnet): bare den filen. " +
        "Foran hver linje står linjenummeret i filen etter endringen, så funn kan oppgis med fil og linje. " +
        "Linjer med + er lagt til, linjer med - er fjernet og har ikke nummer. Diffen viser bare de endrede linjene og noen linjer rundt. Uten pr: #212.",
    skjema = """
    {
      "type": "object",
      "properties": {
        "fil": { "type": "string", "description": "Filen du vil se, f.eks. src/app.js eller app.js. Utelat for hele diffen." },
        "pr": { "type": "number", "description": "Nummeret på pull requesten, f.eks. 213. Utelat for #212." }
      }
    }""",
) { inn ->
    val filer = lesDiffen(finnPr(inn.tekst("pr")))
    val fil = inn.tekst("fil")
    if (!fil.isNullOrEmpty()) finnDiffFil(filer, fil).linjer.joinToString("\n")
    else filer.joinToString("\n") { it.linjer.joinToString("\n") }
}

data class Seksjon(val tittel: String, val tekst: String)

fun lesSeksjoner(): Pair<String, List<Seksjon>> {
    val deler = lesTekst("retningslinjer.md").split(Regex("\n(?=## )"))
    return deler[0] to deler.drop(1).map { Seksjon(it.substringBefore("\n").substring(3), it.trimEnd()) }
}

val lesRetningslinjer = Verktoy(
    navn = "les_retningslinjer",
    beskrivelse = "Leser avdelingens retningslinjer for kode. Hver seksjon har en dato for når den sist ble oppdatert. " +
        "Uten seksjon: hele dokumentet. Med seksjon (nummer eller en del av navnet, f.eks. 1 eller sikkerhet): bare den seksjonen.",
    skjema = """
    {
      "type": "object",
      "properties": {
        "seksjon": { "type": "string", "description": "Nummer (1) eller navn (sikkerhet). Utelat for hele dokumentet." }
      }
    }""",
) { inn ->
    val (innledning, seksjoner) = lesSeksjoner()
    val seksjon = inn.tekst("seksjon")
    if (seksjon.isNullOrEmpty()) return@Verktoy (listOf(innledning.trimEnd()) + seksjoner.map { it.tekst }).joinToString("\n\n")
    val s = seksjon.trim().lowercase()
    val treff = if (Regex("""\d+\.?""").matches(s)) {
        seksjoner.filter { it.tittel.startsWith("${s.replaceFirst(".", "")}.") }
    } else {
        seksjoner.filter { it.tittel.lowercase().contains(s) }
    }
    fun titler(liste: List<Seksjon>) = liste.joinToString("; ") { it.tittel }
    when (treff.size) {
        1 -> treff[0].tekst
        0 -> throw IllegalArgumentException("Fant ingen seksjon som matcher «$seksjon». Seksjonene er: ${titler(seksjoner)}")
        else -> throw IllegalArgumentException("«$seksjon» matcher flere seksjoner: ${titler(treff)}. Bruk nummeret.")
    }
}

val lesFil = Verktoy(
    navn = "les_fil",
    beskrivelse = "Leser en hel fil fra kodeprosjektet slik den var før pull requesten, med linjenummer foran hver linje. " +
        "Bruk den for å se sammenhengen rundt en endring: det som står over og under, og resten av filen. " +
        "Linjenumrene gjelder filen før endringen og kan avvike fra diffen. Filer som er nye i pull requesten, finnes ikke her.",
    skjema = """
    {
      "type": "object",
      "properties": {
        "fil": { "type": "string", "description": "Stien i prosjektet, f.eks. src/app.js." }
      },
      "required": ["fil"]
    }""",
    // TODO: Les filen fra data/repo/ (REPO over) og returner den med linjenummer
    // foran hver linje, på samme form som les_diff («  12 | kode»). Stien kommer
    // fra modellen, så sørg for at den ikke kan peke ut av data/repo/ (../ eller
    // absolutt sti). Finnes ikke filen, kast en IllegalArgumentException som
    // lister filene som finnes.
    kjør = null,
)

val finnBruk = Verktoy(
    navn = "finn_bruk",
    beskrivelse = "Søker etter et navn (funksjon, variabel, tabell, rute) i hele kodeprosjektet slik det var før pull requesten. " +
        "Gir fil, linje og selve linjen for hvert treff. Nyttig for å se hvordan noe brukes andre steder, eller om det brukes i det hele tatt.",
    skjema = """
    {
      "type": "object",
      "properties": {
        "navn": { "type": "string", "description": "Teksten det søkes etter, f.eks. validerOnske." }
      },
      "required": ["navn"]
    }""",
    // TODO: Gå gjennom alle filene under data/repo/ (også undermapper) og returner
    // hver linje som inneholder navn, som mapOf("fil" to ..., "linje" to ..., "tekst" to ...),
    // der fil er stien relativt til data/repo/. Ingen treff er et svar, ikke en feil.
    kjør = null,
)
