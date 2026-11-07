package nisseverksted

/**
 * Oppsettet til en agent: navn og ikon i loggen, system-prompten og verktøyene.
 * Uten system er en nisse en stub, og da sendes den ikke til modellen.
 */
data class Oppsett(
    val navn: String,
    val ikon: String? = null,
    val system: String?,
    val verktøy: List<Verktoy> = emptyList(),
)
