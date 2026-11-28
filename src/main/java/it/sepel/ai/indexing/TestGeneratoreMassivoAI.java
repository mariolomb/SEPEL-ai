package it.sepel.ai.indexing;

public class TestGeneratoreMassivoAI {

    public static void main(String[] args) throws Exception {
        TokenizerAI tokenizer = new TokenizerAI();
        ChunkerAI chunker = new ChunkerAI(tokenizer);
        ImportatoreDocumentiAI importatore = new ImportatoreDocumentiAI();
        GeneratoreEmbeddingAI generatore = new GeneratoreEmbeddingAI();
        ArchivioEmbeddingAI archivio = new ArchivioEmbeddingAI();
        GeneratoreMassivoAI massivo = new GeneratoreMassivoAI(importatore, chunker, generatore, archivio);
        System.out.println("INIZIO GENERAZIONE EMBEDDING");
        massivo.generaTutti();
        System.out.println("FINE GENERAZIONE EMBEDDING");
    }
}
