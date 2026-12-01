package it.sepel.ai.search;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NormalizzatoreRiferimentiAI {

    private static final Pattern NUMERO_ANNO = Pattern.compile("^([0-9]+)/([0-9]{2}|[0-9]{4})$");
    private static final Pattern CAUSA_EUROPEA = Pattern.compile("^([CT])[- ]*([0-9]+)/([0-9]{2}|[0-9]{4})$");

    private NormalizzatoreRiferimentiAI() {
    }

    public static String normalizzaIdentificativo(String valore) {
        if (valore == null || valore.isBlank()) {
            return null;
        }
        String s = Normalizer.normalize(valore, Normalizer.Form.NFC)
                .replace('\u00A0', ' ')
                .replace('\u202F', ' ')
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .replace('\u2011', '-')
                .replace('\u2010', '-')
                .replaceAll("\\s+", " ")
                .trim()
                .toUpperCase(Locale.ROOT);
        s = s.replaceFirst("^(?:N\\.|N°|Nº|NUMERO\\s+)\\s*", "");
        s = s.replaceAll("\\s*/\\s*", "/");
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    public static String normalizzaNumeroAtto(String valore) {
        String s = normalizzaIdentificativo(valore);
        if (s == null) {
            return null;
        }
        Matcher causa = CAUSA_EUROPEA.matcher(s);
        if (causa.matches()) {
            return causa.group(1) + "-" + causa.group(2) + "/" + causa.group(3);
        }
        return s;
    }

    public static String normalizzaProtocollo(String valore) {
        String s = normalizzaIdentificativo(valore);
        if (s == null) {
            return null;
        }
        s = s.replaceFirst("^(?:PROT\\.|PROTOCOLLO\\s+)\\s*", "");
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    public static List<String> generaAliasNumeroAtto(
            String numero, Integer annoAtto, String tipoContenuto) {
        String normalizzato = normalizzaNumeroAtto(numero);
        if (normalizzato == null) {
            return List.of();
        }
        Set<String> alias = new LinkedHashSet<>();
        alias.add(normalizzato);
        if ("NORMATIVA".equals(tipoContenuto)
                || "GIURISPRUDENZA".equals(tipoContenuto)) {
            if (normalizzato.matches("[0-9]+")) {
                alias.add(rimuoviZeriIniziali(normalizzato));
            }
        }
        Matcher composto = NUMERO_ANNO.matcher(normalizzato);
        if (composto.matches() && annoAtto != null
                && ("NORMATIVA".equals(tipoContenuto)
                || "GIURISPRUDENZA".equals(tipoContenuto))) {
            String parteNumero = composto.group(1);
            String parteAnno = composto.group(2);
            if (parteAnno.length() == 4
                    && Integer.parseInt(parteAnno) == annoAtto) {
                alias.add(rimuoviZeriIniziali(parteNumero) + "/" + parteAnno);
            }
        }
        return List.copyOf(alias);
    }

    private static String rimuoviZeriIniziali(String numero) {
        return numero.replaceFirst("^0+(?!$)", "");
    }
}
