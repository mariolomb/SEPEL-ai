package it.sepel.ai.search.portale;

public record DocumentoRicercaPortaleAI(
        String idDocumento,
        Integer idContenuto,
        String tipoContenuto,
        String titolo,
        String sottotitolo,
        String autore,
        String data,
        String testo,
        Double score) {

}
