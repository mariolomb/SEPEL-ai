package it.sepel.ai.search;

import it.sepel.ai.domain.QueryAnalysis;

public record RispostaConversazionaleAI(
        QueryAnalysis.Type tipoMessaggio,
        String domandaOriginale,
        String domandaAutonoma,
        AnalisiConversazionaleAI analisi,
        RispostaAssistenteAI elaborazione,
        ContestoRispostaAI contesto,
        RispostaGenerataAI risposta,
        boolean ricercaEseguita,
        long tempoComplessivo) {

}
