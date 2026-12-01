package it.sepel.ai.search;

public record FonteContestoAI(
        String codice,
        String idDocumento,
        Integer idContenuto,
        String tipoContenuto,
        String titolo,
        String data,
        String testo,
        String modalitaRecupero,
        int pertinenza,
        String ruolo,
        int numeroToken) {

}
