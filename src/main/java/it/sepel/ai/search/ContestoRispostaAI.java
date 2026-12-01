package it.sepel.ai.search;

import java.util.List;

public record ContestoRispostaAI(
        AnalisiDomandaAI analisi,
        List<FonteContestoAI> fonti,
        List<String> avvertenze,
        String testoContesto,
        int numeroToken,
        int fontiEscluse,
        long tempoCostruzione) {

}
