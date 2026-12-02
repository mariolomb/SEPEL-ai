package it.sepel.ai.search;

import it.sepel.ai.domain.QueryAnalysis;

public record AnalisiConversazionaleAI(
        QueryAnalysis.Type tipoMessaggio,
        String domandaAutonoma,
        AnalisiDomandaAI analisi,
        long tokenInput,
        long tokenOutput) {

}
