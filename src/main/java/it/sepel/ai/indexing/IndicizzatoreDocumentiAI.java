package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class IndicizzatoreDocumentiAI {

    private static final Logger log = LoggerFactory.getLogger(IndicizzatoreDocumentiAI.class);
    private static final int BATCH_SIZE = 100;
    private final ElasticsearchClient client;
    private final ImportatoreDocumentiAI importatore;

    public IndicizzatoreDocumentiAI(ElasticsearchClient client) {
        this(client, null);
    }

    public IndicizzatoreDocumentiAI(ElasticsearchClient client, ImportatoreDocumentiAI importatore) {
        this.client = client;
        this.importatore = importatore;
    }

    public void indicizzaDocumenti(List<DocumentoAI> documenti) throws IOException {
        if (documenti.isEmpty()) {
            return;
        }
        BulkRequest.Builder bulk = new BulkRequest.Builder();
        for (DocumentoAI d : documenti) {
            bulk.operations(op -> op.index(i -> i
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .id(d.getIdDocumento())
                    .document(d)));
        }
        BulkResponse response = client.bulk(bulk.build());
        if (response.errors()) {
            for (BulkResponseItem item : response.items()) {
                if (item.error() != null) {
                    log.error("ERRORE INDICIZZAZIONE [{}]: {}", item.id(), item.error().reason());
                }
            }
            throw new IOException("Errore durante indicizzazione bulk");
        }
    }

    public void indicizzaCampione() throws Exception {
        List<DocumentoAI> documenti = new ArrayList<>();
        documenti.add(importatore.caricaDocumento("ARTICOLO_FOCUS", 27579));
        documenti.add(importatore.caricaDocumento("ARTICOLO_RIVISTA", 28024));
        documenti.add(importatore.caricaDocumento("NORMATIVA", 102274));
        documenti.add(importatore.caricaDocumento("NORMATIVA", 125217));
        documenti.add(importatore.caricaDocumento("GIURISPRUDENZA", 114414));
        indicizzaDocumenti(documenti);
        log.info("CAMPIONE INDICIZZATO: {} documenti", documenti.size());
    }

    public void indicizzaTutti() throws Exception {
        long start = System.currentTimeMillis();
        List<Path> paths = importatore.elencoDocumenti();
        List<DocumentoAI> batch = new ArrayList<>();
        int indicizzati = 0;
        for (Path path : paths) {
            DocumentoAI documento = importatore.caricaDocumento(path);
            batch.add(documento);
            if (batch.size() >= BATCH_SIZE) {
                indicizzaDocumenti(batch);
                indicizzati += batch.size();
                batch.clear();
                if (indicizzati % 1000 == 0) {
                    log.info("INDICIZZATI [{}/{}]", indicizzati, paths.size());
                }
            }
        }
        if (!batch.isEmpty()) {
            indicizzaDocumenti(batch);
            indicizzati += batch.size();
        }
        client.indices().refresh(r -> r.index(IndexManagerAI.INDICE_DOCUMENTI));
        log.info("INDICIZZAZIONE TERMINATA | documenti [{}] | durata [{} s]",
                indicizzati, (System.currentTimeMillis() - start) / 1000);
    }
}
