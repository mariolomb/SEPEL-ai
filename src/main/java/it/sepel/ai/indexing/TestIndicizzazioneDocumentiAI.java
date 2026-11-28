package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestIndicizzazioneDocumentiAI {

    public static void main(String[] args) throws Exception {
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            ImportatoreDocumentiAI importatore = new ImportatoreDocumentiAI();
            IndicizzatoreDocumentiAI indicizzatore = new IndicizzatoreDocumentiAI(client, importatore);
            indicizzatore.indicizzaTutti();
            client.indices().refresh(r -> r.index(IndexManagerAI.INDICE_DOCUMENTI));
            System.out.println("FINE INDICIZZAZIONE");
        }
    }
}
