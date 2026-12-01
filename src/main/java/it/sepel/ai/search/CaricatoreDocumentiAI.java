package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.GetResponse;
import it.sepel.ai.indexing.IndexManagerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.Objects;

public class CaricatoreDocumentiAI {

    private final ElasticsearchClient client;

    public CaricatoreDocumentiAI(ElasticsearchClient client) {
        this.client = Objects.requireNonNull(client);
    }

    public DocumentoAI carica(String idDocumento) throws Exception {
        GetResponse<DocumentoAI> response = client.get(g -> g
                .index(IndexManagerAI.INDICE_DOCUMENTI)
                .id(idDocumento), DocumentoAI.class);
        if (!response.found() || response.source() == null) {
            throw new IllegalStateException("Documento assente: " + idDocumento);
        }
        DocumentoAI documento = response.source();
        if (!idDocumento.equals(documento.getIdDocumento())) {
            throw new IllegalStateException("Documento incoerente: " + idDocumento);
        }
        return documento;
    }
}
