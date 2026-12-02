package it.sepel.ai.search.portale;

public record RichiestaRicercaPortaleAI(
        String term,
        String queryType,
        String tipoContenuto,
        String ordinamento,
        int pageIdx,
        int count) {

}
