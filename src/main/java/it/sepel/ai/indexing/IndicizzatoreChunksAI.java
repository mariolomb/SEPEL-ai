package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class IndicizzatoreChunksAI {

    private static final Logger log = LoggerFactory.getLogger(IndicizzatoreChunksAI.class);
    private static final int BATCH_SIZE = 200;
    private final ElasticsearchClient client;
    private final ImportatoreDocumentiAI importatore;
    private final ArchivioEmbeddingAI archivio;
    private final ChunkerAI chunker;

    public IndicizzatoreChunksAI(ElasticsearchClient client) {
        this(client, null, null, null);
    }

    public IndicizzatoreChunksAI(ElasticsearchClient client, ImportatoreDocumentiAI importatore, ArchivioEmbeddingAI archivio, ChunkerAI chunker) {
        this.client = client;
        this.importatore = importatore;
        this.archivio = archivio;
        this.chunker = chunker;
    }

    public void indicizzaChunks(List<DocumentoChunk> chunks) throws IOException {
        if (chunks.isEmpty()) {
            return;
        }
        BulkRequest.Builder bulk = new BulkRequest.Builder();
        long now = System.currentTimeMillis();
        for (DocumentoChunk chunk : chunks) {
            chunk.setDataIndicizzazione(now);
            bulk.operations(op -> op.index(i -> i
                    .index(IndexManagerAI.INDICE_CHUNKS)
                    .id(chunk.getId())
                    .document(chunk)));
        }
        BulkResponse response = client.bulk(bulk.build());
        if (response.errors()) {
            for (BulkResponseItem item : response.items()) {
                if (item.error() != null) {
                    log.error("ERRORE CHUNK [{}]: {}", item.id(), item.error().reason());
                }
            }
            throw new IOException("Errore indicizzazione bulk chunk");
        }
    }

    private List<DocumentoChunk> caricaChunks(DocumentoAI documento) throws Exception {
        List<DocumentoChunk> salvati = archivio.carica(documento.getTipoContenuto(), documento.getIdContenuto());
        List<DocumentoChunk> attesi = chunker.creaChunks(documento);
        if (!archivio.verificaChunks(salvati, attesi)) {
            throw new IllegalStateException("Archivio embedding non valido: " + documento.getIdDocumento());
        }
        for (int i = 0; i < attesi.size(); i++) {
            attesi.get(i).setEmbedding(salvati.get(i).getEmbedding());
        }
        return attesi;
    }

    public void indicizzaCampione() throws Exception {
        DocumentoAI documento = importatore.caricaDocumento("ARTICOLO_FOCUS", 27579);
        List<DocumentoChunk> chunks = caricaChunks(documento);
        indicizzaChunks(chunks);
        client.indices().refresh(r -> r.index(IndexManagerAI.INDICE_CHUNKS));
        log.info("CAMPIONE INDICIZZATO | documento [{}] | chunk [{}]", documento.getIdDocumento(), chunks.size());
    }

    public void indicizzaTutti() throws Exception {
        long start = System.currentTimeMillis();
        List<Path> paths = importatore.elencoDocumenti();
        List<DocumentoChunk> batch = new ArrayList<>();
        int documenti = 0;
        int indicizzati = 0;
        for (Path path : paths) {
            DocumentoAI documento = importatore.caricaDocumento(path);
            List<DocumentoChunk> chunks = caricaChunks(documento);
            for (DocumentoChunk chunk : chunks) {
                batch.add(chunk);
                if (batch.size() >= BATCH_SIZE) {
                    indicizzaChunks(batch);
                    indicizzati += batch.size();
                    batch.clear();
                    if (indicizzati % 1000 == 0) {
                        log.info("CHUNK INDICIZZATI [{}]", indicizzati);
                    }
                }
            }
            documenti++;
        }
        if (!batch.isEmpty()) {
            indicizzaChunks(batch);
            indicizzati += batch.size();
        }
        client.indices().refresh(r -> r.index(IndexManagerAI.INDICE_CHUNKS));
        log.info("INDICIZZAZIONE TERMINATA | documenti [{}] | chunk [{}] | durata [{} s]",
                documenti, indicizzati, (System.currentTimeMillis() - start) / 1000);
    }
}
