package it.sepel.ai.search;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NormalizzatoreArticoliAI {

    private static final String SUFFISSI = "bis|ter|quater|quinquies|sexies|septies|octies|novies|decies|undecies|duodecies|terdecies|quaterdecies|quinquiesdecies|sexiesdecies|septiesdecies|octiesdecies|noviesdecies|vicies";
    private static final Pattern ARTICOLO = Pattern.compile(
            "^(?:(?:articolo|art\\.?)[\\s]*)?([0-9]+)(?:[\\s-]*(" + SUFFISSI + "))?(?=$|[\\s.,;:()])",
            Pattern.CASE_INSENSITIVE);

    private NormalizzatoreArticoliAI() {
    }

    public static String normalizza(String valore) {
        if (valore == null || valore.isBlank()) {
            return null;
        }
        String s = valore.trim()
                .replace('\u00A0', ' ')
                .replace('\u2010', '-')
                .replace('\u2011', '-')
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .toLowerCase(Locale.ROOT);
        Matcher matcher = ARTICOLO.matcher(s);
        if (!matcher.find()) {
            return null;
        }
        String numero = matcher.group(1).replaceFirst("^0+(?!$)", "");
        String suffisso = matcher.group(2);
        return suffisso == null ? numero : numero + "-" + suffisso;
    }
}
