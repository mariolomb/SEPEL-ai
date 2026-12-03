package it.sepel.ai.indexing.domain;

public record RichiestaIndicizzazioneAI(
        String idDocumento,
        Integer idContenuto,
        String tipoContenuto,
        String operazione,
        String documentoJson,
        Long versione,
        Integer tentativi) {

}
