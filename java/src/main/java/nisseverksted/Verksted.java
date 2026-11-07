package nisseverksted;

import static nisseverksted.Nisse.nisse;
import static nisseverksted.Verktoyene.lesDiff;
import static nisseverksted.Verktoyene.lesFil;
import static nisseverksted.Verktoyene.lesPr;
import static nisseverksted.Verktoyene.lesRetningslinjer;

import java.util.List;

/**
 * Verkstedet: hvem som gjør hva. Verksmesteren deler ut pull requesten og
 * setter sammen anmeldelsen. Hver nisse ser bare etter sitt eget, og vet bare
 * det som står i oppdraget fra verksmesteren.
 */
final class Verksted {
    private Verksted() {}

    static final Oppsett sikkerhetsnissen = new Oppsett(
            "sikkerhetsnissen",
            "🔐",
            """
            Du er sikkerhetsnissen i kodegjennomgangen. Du ser etter sikkerhet og personvern i endringene i en pull request, og ingenting annet.

            - Les retningslinjene og diffen for PR-en og filene du får i oppdrag. Trenger du mer sammenheng, les hele filen hvis du har verktøy til det.
            - Se etter det som kan misbrukes: input fra klienten, hemmeligheter, tilgangskontroll og personopplysninger.
            - Oppgi hvert funn med fil og linje (tallet foran | i diffen), hva koden gjør, hvilken retningslinje det gjelder (seksjon og dato) og hvor sikker du er.
            - Lesbarhet, navngiving og stil er ikke din jobb.
            - Finner du ingenting i en fil, si det.""",
            List.of(lesDiff, lesRetningslinjer, lesFil));

    // TODO: Lesbarhetsnissen ser etter det som gjør koden vanskelig å lese og
    // endre: navn, kommentarer og struktur. Skriv system-prompten (se
    // sikkerhetsnissen for mønsteret). Verktøyene er de samme.
    // Så lenge system er null, er nissen en stub og sendes ikke til verksmesteren.
    static final Oppsett lesbarhetsnissen = new Oppsett(
            "lesbarhetsnissen",
            "🔍",
            null,
            List.of(lesDiff, lesRetningslinjer, lesFil));

    static final Oppsett verksmester = new Oppsett(
            "verksmesteren",
            "🎅",
            """
            Du er verksmester i kodegjennomgangen. En pull request har kommet inn, og du setter sammen én anmeldelse som et menneske orker å lese.

            - Les pull requesten og gi hver nisse oppdraget sitt. De har ikke sett noe av det du har sett, så oppdraget må si hvilken PR det gjelder (nummeret), hva den gjør, hvilke filer de skal se på og hva du vil ha tilbake.
            - Sett sammen funnene til én anmeldelse. Hvert funn får fil, linje, hva det gjelder og hvilken nisse som fant det.
            - Avslutt med en dom: snill (kan godkjennes), slem (må fikses først) eller sjekkes to ganger (usikkert, et menneske må se på det). Begrunn dommen kort.
            - Ta bare med det nissene faktisk fant. Er du usikker, si det.
            - Kort og konkret, på norsk.""",
            List.of(
                    lesPr,
                    nisse(
                            "spor_sikkerhetsnissen",
                            "Ser etter sikkerhet og personvern i endringene. Gi den hva PR-en gjør og hvilke filer den skal se på.",
                            sikkerhetsnissen),
                    nisse(
                            "spor_lesbarhetsnissen",
                            "Ser etter det som gjør koden vanskelig å lese og endre. Gi den hva PR-en gjør og hvilke filer den skal se på.",
                            lesbarhetsnissen)));

    static final String eksempelOppgave = "PR #212 har kommet inn. Gå gjennom den og si om den er snill eller slem.";
}
