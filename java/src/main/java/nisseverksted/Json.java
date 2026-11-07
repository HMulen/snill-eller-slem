package nisseverksted;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Litt JSON uten seremoni. Dataene leses som Map og List, i samme rekkefølge som
 * i filen, og skrives ut likt med JSON.stringify(x, null, 2) i Node og
 * json.dumps(x, indent=2) i Python. Da får modellen samme tekst uansett språk.
 */
public final class Json {
    private Json() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Leser en JSON-fil som Map, List, String, Integer, Double, Boolean eller null. */
    @SuppressWarnings("unchecked")
    public static <T> T les(Path fil) {
        try {
            return (T) MAPPER.readValue(fil.toFile(), Object.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Kunne ikke lese " + fil.getFileName() + ": " + e.getMessage(), e);
        }
    }

    /** Leser JSON fra tekst. */
    @SuppressWarnings("unchecked")
    public static <T> T fraTekst(String tekst) {
        try {
            return (T) MAPPER.readValue(tekst, Object.class);
        } catch (IOException e) {
            throw new IllegalArgumentException("Ugyldig JSON: " + e.getMessage(), e);
        }
    }

    /** Et objekt med feltene i den rekkefølgen de står: obj("id", 1, "navn", "Ida"). */
    public static Map<String, Object> obj(Object... nøklerOgVerdier) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < nøklerOgVerdier.length; i += 2) m.put((String) nøklerOgVerdier[i], nøklerOgVerdier[i + 1]);
        return m;
    }

    /** Et tall fra dataene (Integer eller Double) som double. */
    public static double tall(Object verdi) {
        return ((Number) verdi).doubleValue();
    }

    /** Med innrykk på to mellomrom, som JSON.stringify(x, null, 2). */
    public static String pent(Object verdi) {
        StringBuilder sb = new StringBuilder();
        skriv(sb, verdi, "  ", "");
        return sb.toString();
    }

    /** På én linje, som JSON.stringify(x). */
    public static String kompakt(Object verdi) {
        StringBuilder sb = new StringBuilder();
        skriv(sb, verdi, null, "");
        return sb.toString();
    }

    private static void skriv(StringBuilder sb, Object v, String innrykk, String nå) {
        if (v == null) {
            sb.append("null");
        } else if (v instanceof String s) {
            streng(sb, s);
        } else if (v instanceof Double || v instanceof Float) {
            sb.append(desimal(((Number) v).doubleValue()));
        } else if (v instanceof Number || v instanceof Boolean) {
            sb.append(v);
        } else if (v instanceof Map<?, ?> m) {
            if (m.isEmpty()) {
                sb.append("{}");
                return;
            }
            String neste = innrykk == null ? "" : nå + innrykk;
            sb.append('{');
            boolean først = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!først) sb.append(',');
                først = false;
                if (innrykk != null) sb.append('\n').append(neste);
                streng(sb, String.valueOf(e.getKey()));
                sb.append(innrykk == null ? ":" : ": ");
                skriv(sb, e.getValue(), innrykk, neste);
            }
            if (innrykk != null) sb.append('\n').append(nå);
            sb.append('}');
        } else if (v instanceof List<?> l) {
            if (l.isEmpty()) {
                sb.append("[]");
                return;
            }
            String neste = innrykk == null ? "" : nå + innrykk;
            sb.append('[');
            for (int i = 0; i < l.size(); i++) {
                if (i > 0) sb.append(',');
                if (innrykk != null) sb.append('\n').append(neste);
                skriv(sb, l.get(i), innrykk, neste);
            }
            if (innrykk != null) sb.append('\n').append(nå);
            sb.append(']');
        } else {
            streng(sb, v.toString());
        }
    }

    // 8.0 blir 8 og 7.5 blir 7.5, som i JavaScript.
    private static String desimal(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) return "null";
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        return BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
    }

    private static void streng(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }
}
