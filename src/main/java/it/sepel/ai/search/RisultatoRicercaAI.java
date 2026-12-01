package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.DocumentoChunk;

public record RisultatoRicercaAI(
        DocumentoChunk chunk,
        double score,
        int posizione,
        String canale) {

}
