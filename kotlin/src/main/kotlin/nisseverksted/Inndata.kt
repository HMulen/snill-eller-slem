package nisseverksted

/**
 * Argumentene modellen sendte til et verktøy. Alt er valgfritt herfra: et
 * argument som mangler, gir null. Argumenter verktøyet ikke spør etter,
 * ignoreres.
 */
class Inndata(private val verdier: Map<String, Any?>) {
    /** Som tekst, også om modellen sendte et tall. null hvis det mangler. */
    fun tekst(navn: String): String? = when (val v = verdier[navn]) {
        null -> null
        is String -> v
        is Double -> if (v == Math.rint(v) && !v.isInfinite()) v.toLong().toString() else Json.kompakt(v)
        else -> Json.kompakt(v)
    }

    /** Som tall, også om modellen sendte «2» som tekst. null hvis det mangler. */
    fun tall(navn: String): Double? = when (val v = verdier[navn]) {
        null -> null
        is Number -> v.toDouble()
        else -> v.toString().trim().toDoubleOrNull() ?: Double.NaN
    }

    /** Verdien slik den kom, eller null. */
    fun hent(navn: String): Any? = verdier[navn]

    val alle: Map<String, Any?> get() = verdier

    override fun toString(): String = Json.kompakt(verdier)
}
