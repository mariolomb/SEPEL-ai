package it.sepel.ai.indexing;

public class TestChunkingAI {

    public static void main(String[] args) throws Exception {
        TokenizerAI tokenizer = new TokenizerAI();
        ChunkerAI chunker = new ChunkerAI(tokenizer);
        ImportatoreDocumentiAI importatore = new ImportatoreDocumentiAI();
        SimulatoreIndicizzazioneAI simulatore = new SimulatoreIndicizzazioneAI(importatore, chunker);
        System.out.println("INIZIO SIMULAZIONE CHUNKING");
        simulatore.simulaTutti();
        System.out.println("FINE SIMULAZIONE CHUNKING");
    }
}
