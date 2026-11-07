package nisseverksted;

/** Startpunktet: ./gradlew run --args="oppgaven din" */
public final class Main {
    public static void main(String[] args) {
        if (Miljo.hent("ANTHROPIC_API_KEY") == null) {
            System.err.println("Mangler ANTHROPIC_API_KEY. Kopier .env.example til .env i roten av repoet og lim inn nøkkelen.");
            System.exit(1);
        }
        String oppgave = String.join(" ", args).strip();
        if (oppgave.isEmpty()) oppgave = Verksted.eksempelOppgave;
        System.out.println("\n🎄 " + oppgave + "\n");

        Agent.kjørAgent(Verksted.verksmester, oppgave);
        System.exit(0);
    }
}
