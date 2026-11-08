package nisseverksted;

import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.NotFoundException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.TextBlock;

/**
 * ./gradlew sjekk: ett kort kall som viser at nøkkelen og modellen virker,
 * eller sier hva som er galt. Kjør den før start, ikke etter.
 */
public final class Sjekk {
    private static final String ADRESSE = Miljo.hent("ANTHROPIC_BASE_URL", "https://api.anthropic.com");

    public static void main(String[] args) {
        System.out.println("Modell:  " + Agent.MODELL);
        System.out.println("Adresse: " + ADRESSE);

        try {
            Message svar = Agent.hentKlient().messages().create(MessageCreateParams.builder()
                    .model(Agent.MODELL)
                    .maxTokens(1000L)
                    .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                    .addUserMessage("Svar med ett ord: ok")
                    .build());
            String tekst = svar.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text).findFirst().orElse("").strip();
            System.out.println("\n✓ Det virker. Modellen svarte «" + tekst + "». God jul i verkstedet.");
            System.exit(0);
        } catch (Exception e) {
            System.err.println("\n✖ " + forklar(e));
            System.exit(1);
        }
    }

    private static String forklar(Exception e) {
        if (e instanceof UnauthorizedException) {
            return "Nøkkelen ble avvist (401). Sjekk at hele nøkkelen er limt inn i .env, uten mellomrom eller anførselstegn.";
        }
        if (e instanceof PermissionDeniedException) {
            return "Nøkkelen har ikke tilgang (403): " + e.getMessage();
        }
        if (e instanceof NotFoundException) {
            return "Fant ikke modellen «" + Agent.MODELL + "» (404). Sett MODELL i .env til en modell nøkkelen har tilgang til.";
        }
        if (e instanceof RateLimitException) {
            return "For mange kall eller kostnadstaket er nådd (429). Vent litt, eller si fra til arrangørene.";
        }
        if (e instanceof AnthropicIoException) {
            return "Kom ikke fram til " + ADRESSE + ". Sjekk nettet, VPN og eventuell proxy.";
        }
        if (e instanceof AnthropicServiceException s) {
            return "API-et svarte " + s.statusCode() + ": " + e.getMessage();
        }
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }
}
