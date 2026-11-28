package it.sepel.ai.indexing;

import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import retrofit2.HttpException;

public class GeneratoreMassivoAI {

    private static final Logger log = LoggerFactory.getLogger(GeneratoreMassivoAI.class);
    private static final int MAX_TENTATIVI = 5;
    private final ImportatoreDocumentiAI importatore;
    private final ChunkerAI chunker;
    private final GeneratoreEmbeddingAI generatore;
    private final ArchivioEmbeddingAI archivio;
    private final List<DocumentoChunk> batch = new ArrayList<>();
    private final Map<String, List<DocumentoChunk>> documentiInCorso = new LinkedHashMap<>();
    private int documentiGenerati;
    private int documentiSaltati;
    private int chunkGenerati;
    private int chunkSaltati;
    private int richiesteCompletate;

    public GeneratoreMassivoAI(ImportatoreDocumentiAI importatore, ChunkerAI chunker, GeneratoreEmbeddingAI generatore, ArchivioEmbeddingAI archivio) {
        this.importatore = importatore;
        this.chunker = chunker;
        this.generatore = generatore;
        this.archivio = archivio;
    }

    public void generaTutti() throws Exception {
        genera(0);
    }

    public void genera(int limiteDocumenti) throws Exception {
        if (limiteDocumenti < 0) {
            throw new IllegalArgumentException("Limite documenti negativo");
        }
        long start = System.currentTimeMillis();
        List<Path> paths = importatore.elencoDocumenti();
        int nuoviDocumenti = 0;
        for (Path path : paths) {
            DocumentoAI documento = importatore.caricaDocumento(path);
            List<DocumentoChunk> chunks = chunker.creaChunks(documento);
            if (giaElaborato(documento, chunks)) {
                documentiSaltati++;
                chunkSaltati += chunks.size();
                continue;
            }
            documentiInCorso.put(documento.getIdDocumento(), chunks);
            for (DocumentoChunk chunk : chunks) {
                batch.add(chunk);
                if (batch.size() >= GeneratoreEmbeddingAI.BATCH_SIZE) {
                    elaboraBatch();
                }
            }
            nuoviDocumenti++;
            if (limiteDocumenti > 0 && nuoviDocumenti >= limiteDocumenti) {
                break;
            }
        }
        if (!batch.isEmpty()) {
            elaboraBatch();
        }
        if (!documentiInCorso.isEmpty()) {
            throw new IllegalStateException("Documenti rimasti incompleti");
        }
        log.info("GENERAZIONE TERMINATA");
        log.info("Documenti generati: {}", documentiGenerati);
        log.info("Documenti già presenti: {}", documentiSaltati);
        log.info("Chunk generati: {}", chunkGenerati);
        log.info("Chunk già presenti: {}", chunkSaltati);
        log.info("Richieste API completate: {}", richiesteCompletate);
        log.info("Durata: {} secondi", (System.currentTimeMillis() - start) / 1000);
    }

    private boolean giaElaborato(DocumentoAI documento, List<DocumentoChunk> chunks) {
        if (!archivio.esiste(documento.getTipoContenuto(), documento.getIdContenuto())) {
            return false;
        }
        try {
            List<DocumentoChunk> salvati = archivio.carica(documento.getTipoContenuto(), documento.getIdContenuto());
            return archivio.verificaChunks(salvati, chunks);
        } catch (IOException e) {
            log.warn("Archivio non leggibile: {}", documento.getIdDocumento());
            return false;
        }
    }

    private void elaboraBatch() throws Exception {
        long start = System.currentTimeMillis();
        generaConRetry(batch);
        richiesteCompletate++;
        chunkGenerati += batch.size();
        salvaDocumentiCompletati();
        log.info("BATCH [{}] | chunk [{}] | durata [{} ms] | documenti salvati [{}] | chunk totali [{}]",
                richiesteCompletate, batch.size(), System.currentTimeMillis() - start, documentiGenerati, chunkGenerati + chunkSaltati);
        batch.clear();
    }

    private void salvaDocumentiCompletati() throws IOException {
        Iterator<Map.Entry<String, List<DocumentoChunk>>> iterator = documentiInCorso.entrySet().iterator();
        while (iterator.hasNext()) {
            List<DocumentoChunk> chunks = iterator.next().getValue();
            boolean completo = chunks.stream().allMatch(c -> c.getEmbedding() != null);
            if (completo) {
                archivio.salva(chunks);
                documentiGenerati++;
                iterator.remove();
            }
        }
    }

    private void generaConRetry(List<DocumentoChunk> chunks) throws Exception {
        for (int tentativo = 1; tentativo <= MAX_TENTATIVI; tentativo++) {
            try {
                generatore.generaEmbedding(chunks);
                return;
            } catch (Exception e) {
                if (!erroreTemporaneo(e) || tentativo == MAX_TENTATIVI) {
                    throw e;
                }
                long attesa = 5000L * (1L << (tentativo - 1));
                log.warn("Errore temporaneo API | tentativo [{}] | attesa [{} ms]", tentativo, attesa);
                Thread.sleep(attesa);
            }
        }
    }

    private boolean erroreTemporaneo(Throwable e) {
        Throwable causa = e;
        while (causa != null) {
            if (causa instanceof HttpException) {
                int status = ((HttpException) causa).code();
                return status == 408 || status == 429 || status >= 500 && status < 600;
            }
            if (causa instanceof IOException) {
                return true;
            }
            causa = causa.getCause();
        }
        return false;
    }
}
