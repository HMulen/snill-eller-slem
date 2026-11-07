package nisseverksted;

import java.util.Collections;
import java.util.Map;

/**
 * Argumentene modellen sendte til et verktøy. Alt er valgfritt herfra: et
 * argument som mangler, gir null. Argumenter verktøyet ikke spør etter,
 * ignoreres.
 */
public final class Inndata {
    private final Map<String, Object> verdier;

    public Inndata(Map<String, Object> verdier) {
        this.verdier = verdier == null ? Map.of() : verdier;
    }

    /** Som tekst, også om modellen sendte et tall. null hvis det mangler. */
    public String tekst(String navn) {
        Object v = verdier.get(navn);
        if (v == null) return null;
        if (v instanceof Double d && d == Math.rint(d) && !d.isInfinite()) return Long.toString(d.longValue());
        return v instanceof String s ? s : Json.kompakt(v);
    }

    /** Som tekst, eller standard hvis det mangler. */
    public String tekst(String navn, String standard) {
        String v = tekst(navn);
        return v != null ? v : standard;
    }

    /** Som tall, også om modellen sendte «2» som tekst. null hvis det mangler. */
    public Double tall(String navn) {
        Object v = verdier.get(navn);
        if (v == null) return null;
        if (v instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(String.valueOf(v).strip());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Verdien slik den kom, eller null. */
    public Object hent(String navn) {
        return verdier.get(navn);
    }

    public Map<String, Object> alle() {
        return Collections.unmodifiableMap(verdier);
    }

    @Override
    public String toString() {
        return Json.kompakt(verdier);
    }
}
