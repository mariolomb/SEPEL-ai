package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.indices.CreateIndexResponse;
import java.io.IOException;
import java.io.InputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class IndexManagerAI {

    private static final Logger log = LoggerFactory.getLogger(IndexManagerAI.class);
    public static final String INDICE_DOCUMENTI = "sepel_documenti_v1";
    public static final String INDICE_CHUNKS = "sepel_chunks_v1";
    private final ElasticsearchClient client;

    public IndexManagerAI(ElasticsearchClient client) {
        this.client = client;
    }

    public void creaIndici() throws IOException {
        creaIndice(INDICE_DOCUMENTI, "/elasticsearch/sepel_documenti.json");
        creaIndice(INDICE_CHUNKS, "/elasticsearch/sepel_chunks.json");
    }

    private void creaIndice(String nomeIndice, String mappingResource) throws IOException {
        if (client.indices().exists(e -> e.index(nomeIndice)).value()) {
            log.info("Indice già esistente: {}", nomeIndice);
            return;
        }
        try (InputStream mapping = getClass().getResourceAsStream(mappingResource)) {
            if (mapping == null) {
                throw new IOException("Mapping non trovato: " + mappingResource);
            }
            CreateIndexResponse response = client.indices().create(c -> c
                    .index(nomeIndice)
                    .withJson(mapping));
            if (!response.acknowledged()) {
                throw new IOException("Creazione indice non confermata: " + nomeIndice);
            }
            log.info("Indice creato: {}", nomeIndice);
        }
    }
}
