package it.sepel.ai.search;

import java.util.List;

public record RisultatoRerankingAI(
        RisultatoRetrievalAI retrieval,
        List<FonteSelezionataAI> fonti,
        int numeroCandidatiEsaminati,
        int tokenInput,
        int tokenOutput,
        long tempoReranking) {

}
