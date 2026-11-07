package nisseverksted

import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.nio.file.Path

/**
 * Litt JSON uten seremoni. Dataene leses som Map og List, i samme rekkefølge som
 * i filen, og skrives ut likt med JSON.stringify(x, null, 2) i Node og
 * json.dumps(x, indent=2) i Python. Da får modellen samme tekst uansett språk.
 */
object Json {
    private val mapper = ObjectMapper()

    /** Leser en JSON-fil som Map, List, String, Int, Double, Boolean eller null. */
    @Suppress("UNCHECKED_CAST")
    fun <T> les(fil: Path): T = try {
        mapper.readValue(fil.toFile(), Any::class.java) as T
    } catch (e: java.io.IOException) {
        throw IllegalStateException("Kunne ikke lese ${fil.fileName}: ${e.message}", e)
    }

    /** Leser JSON fra tekst. */
    @Suppress("UNCHECKED_CAST")
    fun <T> fraTekst(tekst: String): T = try {
        mapper.readValue(tekst, Any::class.java) as T
    } catch (e: java.io.IOException) {
        throw IllegalArgumentException("Ugyldig JSON: ${e.message}", e)
    }

    /** Med innrykk på to mellomrom, som JSON.stringify(x, null, 2). */
    fun pent(verdi: Any?): String = buildString { skriv(this, verdi, "  ", "") }

    /** På én linje, som JSON.stringify(x). */
    fun kompakt(verdi: Any?): String = buildString { skriv(this, verdi, null, "") }

    private fun skriv(sb: StringBuilder, v: Any?, innrykk: String?, nå: String) {
        when (v) {
            null -> sb.append("null")
            is String -> streng(sb, v)
            is Double -> sb.append(desimal(v))
            is Float -> sb.append(desimal(v.toDouble()))
            is Number, is Boolean -> sb.append(v)
            is Map<*, *> -> beholder(sb, v.entries.toList(), '{', '}', innrykk, nå) { e, neste ->
                streng(sb, e.key.toString())
                sb.append(if (innrykk == null) ":" else ": ")
                skriv(sb, e.value, innrykk, neste)
            }
            is List<*> -> beholder(sb, v, '[', ']', innrykk, nå) { e, neste -> skriv(sb, e, innrykk, neste) }
            else -> streng(sb, v.toString())
        }
    }

    private fun <T> beholder(sb: StringBuilder, deler: List<T>, start: Char, slutt: Char, innrykk: String?, nå: String, del: (T, String) -> Unit) {
        if (deler.isEmpty()) {
            sb.append(start).append(slutt)
            return
        }
        val neste = if (innrykk == null) "" else nå + innrykk
        sb.append(start)
        deler.forEachIndexed { i, d ->
            if (i > 0) sb.append(',')
            if (innrykk != null) sb.append('\n').append(neste)
            del(d, neste)
        }
        if (innrykk != null) sb.append('\n').append(nå)
        sb.append(slutt)
    }

    // 8.0 blir 8 og 7.5 blir 7.5, som i JavaScript.
    private fun desimal(d: Double): String = when {
        d.isNaN() || d.isInfinite() -> "null"
        d == Math.rint(d) && Math.abs(d) < 1e15 -> d.toLong().toString()
        else -> BigDecimal.valueOf(d).stripTrailingZeros().toPlainString()
    }

    private fun streng(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000c' -> sb.append("\\f")
                else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }
}

/** Et tall fra dataene (Int eller Double) som Double. */
fun Any?.somTall(): Double = (this as Number).toDouble()
