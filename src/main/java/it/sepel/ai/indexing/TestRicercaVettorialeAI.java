package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.embedding.EmbeddingRequest;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.time.Duration;
import java.util.List;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestRicercaVettorialeAI {

    public static void main(String[] args) throws Exception {
        String domanda = "attribuzione del cognome materno ai figli";
        String apiKey = System.getProperty("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getenv("OPENAI_API_KEY");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OPENAI_API_KEY non valorizzata");
        }
        OpenAiService service = new OpenAiService(apiKey, Duration.ofSeconds(120));
        EmbeddingRequest request = EmbeddingRequest.builder()
                .model(ConfigurazioneChunking.MODELLO_EMBEDDING)
                .input(List.of(domanda))
                .build();
        List<Float> embedding = service.createEmbeddings(request).getData().get(0)
                .getEmbedding().stream().map(Double::floatValue).toList();
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            SearchResponse<DocumentoChunk> response = client.search(s -> s
                    .index(IndexManagerAI.INDICE_CHUNKS)
                    .size(50)
                    .query(q -> q.scriptScore(ss -> ss
                            .query(f -> f.term(t -> t
                                    .field("idArgomenti")
                                    .value(230)))
                            .script(sc -> sc.inline(i -> i
                                    .source("""
    double semantica = (cosineSimilarity(params.queryVector, 'embedding') + 1.0) / 2.0;
    double temporale = 1.0;
    double autorevolezza = 1.0;
    double pesoTemporale = 0.15;
    String tipo = doc['tipoContenuto'].value;
    if (tipo.equals('NORMATIVA')) {
        autorevolezza = 1.05;
        pesoTemporale = 0.0;
    } else if (tipo.equals('GIURISPRUDENZA')) {
        autorevolezza = 1.05;
        pesoTemporale = 0.05;
    } else if (tipo.equals('PRASSI')) {
        autorevolezza = 1.03;
        pesoTemporale = 0.10;
    } else if (tipo.equals('QUESITO')) {
        autorevolezza = 0.97;
        pesoTemporale = 0.20;
    } else if (tipo.equals('CORSO')) {
        autorevolezza = 0.95;
        pesoTemporale = 0.15;
    } else if (tipo.equals('MODULO_GEMO')) {
        autorevolezza = 0.95;
        pesoTemporale = 0.10;
    }
    if (doc['data'].size() != 0) {
        double giorni = Math.max(0.0, (params.now - doc['data'].value.toInstant().toEpochMilli()) / 86400000.0);
        double distanza = Math.max(0.0, giorni - 730.0);
        temporale = Math.exp(-Math.log(2.0) * Math.pow(distanza / 1825.0, 2.0));
    }
    return semantica * autorevolezza * (1.0 - pesoTemporale + pesoTemporale * temporale);
    """)
                                    .params("queryVector", co.elastic.clients.json.JsonData.of(embedding))
                                    .params("now", co.elastic.clients.json.JsonData.of(System.currentTimeMillis()))))))
                    .collapse(c -> c.field("idDocumento"))
                    .source(src -> src.filter(f -> f.includes(
                            "idDocumento", "titolo", "tipoContenuto", "data", "numeroChunk"))),
                    DocumentoChunk.class);
            int posizione = 1;
            System.out.println("DOMANDA: " + domanda);
            System.out.println("TEMPO ELASTICSEARCH: " + response.took() + " ms");
            for (Hit<DocumentoChunk> hit : response.hits().hits()) {
                DocumentoChunk c = hit.source();
                System.out.printf("%02d | %.6f | %s | %s | chunk %d | %s%n",
                        posizione++, hit.score(), c.getIdDocumento(),
                        c.getData(), c.getNumeroChunk(), c.getTitolo());
            }

            SearchResponse<DocumentoChunk> verifica = client.search(s -> s
                    .index(IndexManagerAI.INDICE_CHUNKS)
                    .size(2)
                    .query(q -> q.scriptScore(ss -> ss
                            .query(f -> f.terms(t -> t
                                    .field("idDocumento")
                                    .terms(v -> v.value(List.of(
                                            co.elastic.clients.elasticsearch._types.FieldValue.of("ARTICOLO_FOCUS:27579"),
                                            co.elastic.clients.elasticsearch._types.FieldValue.of("ARTICOLO_RIVISTA:28024"))))))
                            .script(sc -> sc.inline(i -> i
                                    .source("(cosineSimilarity(params.queryVector, 'embedding') + 1.0) / 2.0")
                                    .params("queryVector", co.elastic.clients.json.JsonData.of(embedding))))))
                    .collapse(c -> c.field("idDocumento"))
                    .source(src -> src.filter(f -> f.includes(
                            "idDocumento", "titolo", "data", "numeroChunk"))),
                    DocumentoChunk.class);
            System.out.println("VERIFICA SIMILARITA ESATTA DEI DOCUMENTI TARGET");
            for (Hit<DocumentoChunk> hit : verifica.hits().hits()) {
                DocumentoChunk c = hit.source();
                System.out.printf("%.6f | %s | %s | chunk %d | %s%n",
                        hit.score(), c.getIdDocumento(), c.getData(), c.getNumeroChunk(), c.getTitolo());
            }
        }
    }
}
