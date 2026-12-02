package it.sepel.ai.search.portale;

import java.util.List;
import java.util.Map;

public record RisultatoRicercaPortaleAI(
        String term,
        String queryType,
        String tipoContenuto,
        String ordinamento,
        int pageIdx,
        int totalPagesCount,
        int totalRecordsCount,
        Map<String, Long> conteggi,
        List<DocumentoRicercaPortaleAI> records,
        boolean risultatiLimitati,
        long tempoRicerca) {

}
