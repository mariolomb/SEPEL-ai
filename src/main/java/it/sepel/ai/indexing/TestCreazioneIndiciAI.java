package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestCreazioneIndiciAI {

    public static void main(String[] args) throws Exception {
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            System.out.println("Cluster: " + client.info().clusterName());
            System.out.println("Versione: " + client.info().version().number());
            IndexManagerAI indexManager = new IndexManagerAI(client);
            indexManager.creaIndici();
            System.out.println("CREAZIONE INDICI TERMINATA");
        }
    }
}
