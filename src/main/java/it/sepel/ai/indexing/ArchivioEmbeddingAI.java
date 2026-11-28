package it.sepel.ai.indexing;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;

public class ArchivioEmbeddingAI {

    private static final Path ARCHIVIO_PATH = Paths.get("/home/mario/Scrivania/db/sepel_embeddings_v1");
    private final ObjectMapper objectMapper = new ObjectMapper();

    public Path getPath(String tipoContenuto, Integer idContenuto) {
        return ARCHIVIO_PATH.resolve(tipoContenuto).resolve(idContenuto + ".json");
    }

    public void salva(List<DocumentoChunk> chunks) throws IOException {
        if (chunks == null || chunks.isEmpty()) {
            throw new IllegalArgumentException("Lista chunk vuota");
        }
        DocumentoChunk primo = chunks.get(0);
        if (!verificaChunks(chunks, chunks)) {
            throw new IllegalStateException("Chunk non validi: " + primo.getIdDocumento());
        }
        Path destinazione = getPath(primo.getTipoContenuto(), primo.getIdContenuto());
        Files.createDirectories(destinazione.getParent());
        Path temporaneo = Files.createTempFile(destinazione.getParent(), "embedding-", ".tmp");
        try {
            objectMapper.writeValue(temporaneo.toFile(), chunks);
            Files.move(temporaneo, destinazione, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporaneo);
        }
    }

    public List<DocumentoChunk> carica(String tipoContenuto, Integer idContenuto) throws IOException {
        Path path = getPath(tipoContenuto, idContenuto);
        return objectMapper.readValue(path.toFile(), new TypeReference<List<DocumentoChunk>>() {
        });
    }

    public boolean esiste(String tipoContenuto, Integer idContenuto) {
        return Files.isRegularFile(getPath(tipoContenuto, idContenuto));
    }

    public boolean verificaChunks(List<DocumentoChunk> salvati, List<DocumentoChunk> attesi) {
        if (salvati == null || attesi == null || salvati.isEmpty() || salvati.size() != attesi.size()) {
            return false;
        }
        String idDocumento = attesi.get(0).getIdDocumento();
        for (int i = 0; i < salvati.size(); i++) {
            DocumentoChunk s = salvati.get(i);
            DocumentoChunk a = attesi.get(i);
            if (!Objects.equals(idDocumento, s.getIdDocumento())
                    || !Objects.equals(s.getId(), a.getId())
                    || !Objects.equals(s.getNumeroChunk(), i)
                    || !Objects.equals(s.getTotaleChunk(), salvati.size())
                    || !Objects.equals(s.getModelloEmbedding(), ConfigurazioneChunking.MODELLO_EMBEDDING)
                    || !Objects.equals(s.getVersioneChunking(), ConfigurazioneChunking.VERSIONE_CHUNKING)
                    || !Objects.equals(TestoEmbeddingAI.build(s), TestoEmbeddingAI.build(a))
                    || !verificaVettore(s.getEmbedding())) {
                return false;
            }
        }
        return true;
    }

    private boolean verificaVettore(List<Double> vettore) {
        if (vettore == null || vettore.size() != ConfigurazioneChunking.DIMENSIONI_EMBEDDING) {
            return false;
        }
        double norma = 0;
        for (Double valore : vettore) {
            if (valore == null || !Double.isFinite(valore)) {
                return false;
            }
            norma += valore * valore;
        }
        return Double.isFinite(norma) && norma > 0;
    }
}
