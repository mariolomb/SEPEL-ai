package it.sepel.ai.indexing;

import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.util.StringJoiner;

public final class TestoEmbeddingAI {

    private TestoEmbeddingAI() {
    }

    public static String build(DocumentoChunk chunk) {
        StringJoiner testo = new StringJoiner("\n\n");
        aggiungi(testo, chunk.getTitolo());
        aggiungi(testo, chunk.getTitoloParte());
        aggiungi(testo, chunk.getTestoChunk());
        return testo.toString();
    }

    private static void aggiungi(StringJoiner testo, String valore) {
        if (valore != null && !valore.isBlank()) {
            testo.add(valore.strip());
        }
    }
}
