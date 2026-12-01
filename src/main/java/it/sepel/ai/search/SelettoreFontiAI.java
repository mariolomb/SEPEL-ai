package it.sepel.ai.search;

@FunctionalInterface
public interface SelettoreFontiAI {

    RisultatoRerankingAI seleziona(RisultatoRetrievalAI retrieval) throws Exception;
}
