package it.sepel.ai.search;

public record RispostaAssistenteAI(
        RisultatoRetrievalAI retrieval,
        RisultatoRerankingAI reranking,
        ContestoRispostaAI contesto,
        RispostaGenerataAI risposta,
        long tempoComplessivo) {

}
