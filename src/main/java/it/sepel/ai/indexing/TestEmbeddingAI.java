package it.sepel.ai.indexing;

import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.util.List;

public class TestEmbeddingAI {

    public static void main(String[] args) throws Exception {
        TokenizerAI tokenizer = new TokenizerAI();
        ChunkerAI chunker = new ChunkerAI(tokenizer);
        ImportatoreDocumentiAI importatore = new ImportatoreDocumentiAI();
        GeneratoreEmbeddingAI generatore = new GeneratoreEmbeddingAI();
        DocumentoAI documento = importatore.caricaDocumento("ARTICOLO_FOCUS", 27579);
        List<DocumentoChunk> chunks = chunker.creaChunks(documento);
        long start = System.currentTimeMillis();
        generatore.generaEmbedding(chunks);

        ArchivioEmbeddingAI archivio = new ArchivioEmbeddingAI();
        archivio.salva(chunks);
        List<DocumentoChunk> salvati = archivio.carica(documento.getTipoContenuto(), documento.getIdContenuto());
        System.out.println("Chunk salvati: " + salvati.size());
        System.out.println("Archivio valido: " + archivio.verificaChunks(salvati, chunks));

        for (DocumentoChunk chunk : chunks) {
            double norma = Math.sqrt(chunk.getEmbedding().stream()
                    .mapToDouble(v -> v * v).sum());
            System.out.printf("%s | token [%d] | dimensioni [%d] | norma [%.6f]%n",
                    chunk.getId(), chunk.getNumeroToken(), chunk.getEmbedding().size(), norma);
        }
        System.out.println("Embedding generati: " + chunks.size());
        System.out.println("Durata: " + (System.currentTimeMillis() - start) + " ms");
    }
}
