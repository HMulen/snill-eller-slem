// Startpunktet: ./gradlew run --args="oppgaven din"
package nisseverksted

import kotlin.system.exitProcess

fun main(args: Array<String>) {
    if (Miljo.hent("ANTHROPIC_API_KEY") == null) {
        System.err.println("Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.")
        exitProcess(1)
    }
    val oppgave = args.joinToString(" ").trim().ifEmpty { eksempelOppgave }
    println("\n🎄 $oppgave\n")

    kjørAgent(verksmester, oppgave)
    exitProcess(0)
}
