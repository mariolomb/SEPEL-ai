package it.sepel.ai.search;

import java.util.List;

public final class ConfigurazioneSelezioneAI {

    public static final int MAX_TOKEN_CONTESTO = 60000;

    public record QuotaTipo(
            String tipoContenuto,
            int maxDocumenti,
            int budgetToken) {

    }
    public static final List<QuotaTipo> QUOTE = List.of(
            new QuotaTipo("NORMATIVA", 8, 12000),
            new QuotaTipo("GIURISPRUDENZA", 8, 12000),
            new QuotaTipo("PRASSI", 8, 8000),
            new QuotaTipo("ARTICOLO_RIVISTA", 5, 7000),
            new QuotaTipo("ARTICOLO_FOCUS", 5, 6000),
            new QuotaTipo("QUESITO", 10, 12000),
            new QuotaTipo("CORSO", 2, 2000),
            new QuotaTipo("MODULO_GEMO", 2, 1000));

    private ConfigurazioneSelezioneAI() {
    }
}
