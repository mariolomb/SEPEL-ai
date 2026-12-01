package it.sepel.ai.search;

public record FonteSelezionataAI(
        CandidatoRicercaAI candidato,
        int pertinenza,
        String ruolo,
        String motivazione,
        boolean riferimentoEsplicitoVerificato) {

}
