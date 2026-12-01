package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import it.sepel.ai.indexing.IndexManagerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class CaricatoreMetadatiAI {

    private final ElasticsearchClient client;

    public CaricatoreMetadatiAI(ElasticsearchClient client) {
        this.client = Objects.requireNonNull(client);
    }

    public Map<String, DocumentoAI> carica(List<String> ids) throws Exception {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<String> unici = ids.stream().distinct().toList();
        if (unici.size() > 10000) {
            throw new IllegalArgumentException("Troppi documenti richiesti");
        }
        List<FieldValue> valori = unici.stream()
                .map(FieldValue::of)
                .toList();
        SearchResponse<DocumentoAI> response = client.search(s -> s
                .index(IndexManagerAI.INDICE_DOCUMENTI)
                .size(unici.size())
                .trackTotalHits(t -> t.enabled(true))
                .query(q -> q.terms(t -> t
                        .field("idDocumento")
                        .terms(v -> v.value(valori))))
                .source(src -> src.filter(f -> f.includes(
                        "idDocumento",
                        "idContenuto",
                        "tipoContenuto",
                        "titolo",
                        "sottotitolo",
                        "autore",
                        "data",
                        "classificazioni",
                        "idNaturaAtto",
                        "naturaAtto",
                        "numeroAtto",
                        "numeroAttoNormalizzato",
                        "aliasNumeroAtto",
                        "annoAtto",
                        "idOrgano",
                        "organo",
                        "idRegione",
                        "protocollo",
                        "protocolloNormalizzato",
                        "numeroGU",
                        "dataGU"))),
                DocumentoAI.class);
        if (response.timedOut() || response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Caricamento metadati incompleto");
        }
        Map<String, DocumentoAI> risultati = new LinkedHashMap<>();
        for (Hit<DocumentoAI> hit : response.hits().hits()) {
            DocumentoAI documento = hit.source();
            if (documento == null || !hit.id().equals(documento.getIdDocumento())) {
                throw new IllegalStateException("Documento non valido: " + hit.id());
            }
            risultati.put(documento.getIdDocumento(), documento);
        }
        return risultati;
    }
}
