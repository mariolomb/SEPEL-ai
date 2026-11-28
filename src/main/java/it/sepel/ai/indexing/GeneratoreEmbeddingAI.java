package it.sepel.ai.indexing;

import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.embedding.Embedding;
import com.theokanning.openai.embedding.EmbeddingRequest;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class GeneratoreEmbeddingAI {

    public static final int BATCH_SIZE = 50;
    private final OpenAiService service;

    public GeneratoreEmbeddingAI() {
        String apiKey = System.getProperty("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getenv("OPENAI_API_KEY");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OPENAI_API_KEY non valorizzata");
        }
        service = new OpenAiService(apiKey, Duration.ofSeconds(120));
    }

    public void generaEmbedding(List<DocumentoChunk> chunks) throws Exception {
        if (chunks.isEmpty()) {
            return;
        }
        if (chunks.size() > BATCH_SIZE) {
            throw new IllegalArgumentException("Batch troppo grande: " + chunks.size());
        }
        List<String> testi = new ArrayList<>();
        for (DocumentoChunk chunk : chunks) {
            String testo = TestoEmbeddingAI.build(chunk);
            if (testo.isBlank()) {
                throw new IllegalStateException("Testo embedding vuoto: " + chunk.getId());
            }
            testi.add(testo);
        }
        EmbeddingRequest request = EmbeddingRequest.builder()
                .model(ConfigurazioneChunking.MODELLO_EMBEDDING)
                .input(testi)
                .build();
        List<Embedding> risultati = service.createEmbeddings(request).getData();
        if (risultati == null || risultati.size() != chunks.size()) {
            throw new IllegalStateException("Numero embedding restituiti non valido");
        }
        List<List<Double>> vettori = new ArrayList<>(Collections.nCopies(chunks.size(), null));
        for (Embedding risultato : risultati) {
            int index = risultato.getIndex();
            if (index < 0 || index >= chunks.size() || vettori.get(index) != null) {
                throw new IllegalStateException("Indice embedding non valido: " + index);
            }
            List<Double> vettore = risultato.getEmbedding();
            verificaVettore(vettore);
            vettori.set(index, vettore);
        }
        for (int i = 0; i < chunks.size(); i++) {
            chunks.get(i).setEmbedding(vettori.get(i));
            chunks.get(i).setModelloEmbedding(ConfigurazioneChunking.MODELLO_EMBEDDING);
        }
    }

    private void verificaVettore(List<Double> vettore) {
        if (vettore == null || vettore.size() != ConfigurazioneChunking.DIMENSIONI_EMBEDDING) {
            throw new IllegalStateException("Dimensione embedding non valida");
        }
        double norma = 0;
        for (Double valore : vettore) {
            if (valore == null || !Double.isFinite(valore)) {
                throw new IllegalStateException("Valore embedding non valido");
            }
            norma += valore * valore;
        }
        if (!Double.isFinite(norma) || norma <= 0) {
            throw new IllegalStateException("Norma embedding non valida");
        }
    }
}
