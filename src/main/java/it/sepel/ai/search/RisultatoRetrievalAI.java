package it.sepel.ai.search;

import java.util.List;

public record RisultatoRetrievalAI(
        AnalisiDomandaAI analisi,
        List<CandidatoRicercaAI> candidati,
        List<RisultatoRiferimentoAI> risultatiRiferimenti,
        int candidatiPrimaDeduplicazione,
        long tempoAnalisi,
        long tempoEmbedding,
        long tempoRicercaIbrida,
        long tempoRiferimenti,
        long tempoMetadati,
        long tempoDeduplicazione,
        long tempoComplessivo) {

}
