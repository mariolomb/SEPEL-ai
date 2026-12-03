package it.sepel.ai.search.portale;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.openai.OpenAIManager;
import it.sepel.ai.search.*;
import java.util.List;
import java.util.Locale;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestPertinenzaRicercaAI {

    private static final List<String> DOMANDE = List.of(
            "Attribuzione del cognome ai figli",
            "Cancellazione anagrafica per irreperibilità",
            "Cremazione e dispersione delle ceneri",
            "Sostituzione della frizione di un trattore agricolo"
    );

    public static void main(String[] args) throws Exception {
        String apiKey = System.getProperty("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getenv("OPENAI_API_KEY");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OPENAI_API_KEY non valorizzata");
        }
        System.setProperty("OPENAI_API_KEY", apiKey);
        try (RestClient restClient = RestClient.builder(
                new HttpHost("localhost", 9200, "http")).build()) {
            RestClientTransport transport = new RestClientTransport(
                    restClient, new JacksonJsonpMapper());
            ElasticsearchClient client = new ElasticsearchClient(transport);
            OpenAIManager openAIManager = new OpenAIManager();
            MotoreRicercaAI motore = new MotoreRicercaAI(client);
            for (String domanda : DOMANDE) {
                List<Float> embedding = openAIManager.generateEmbedding(domanda)
                        .stream().map(Double::floatValue).toList();
                System.out.println("\n============================================================");
                System.out.println("DOMANDA: " + domanda);
                System.out.println("============================================================");
                for (ConfigurazioneRicercaTipo base : ConfigurazioneRicercaAI.TIPOLOGIE) {
                    ConfigurazioneRicercaTipo configurazione
                            = new ConfigurazioneRicercaTipo(
                                    base.tipoContenuto(),
                                    300,
                                    0.0,
                                    base.offsetAnni(),
                                    base.scalaAnni(),
                                    base.pesoVettoriale(),
                                    base.pesoBm25());
                    List<RisultatoRicercaAI> risultati = motore.ricercaVettoriale(
                            embedding, configurazione,
                            List.of(), List.of(), List.of());
                    stampaRisultati(base.tipoContenuto(), risultati);
                }
            }
        }
    }

    private static void stampaRisultati(
            String tipo, List<RisultatoRicercaAI> risultati) {
        System.out.println("\nTIPO: " + tipo);
        System.out.println("Documenti recuperati: " + risultati.size());
        for (double soglia : new double[]{0.20, 0.25, 0.30, 0.35, 0.40, 0.45, 0.50, 0.55, 0.60}) {
            long numero = risultati.stream()
                    .filter(r -> coseno(r) >= soglia)
                    .count();
            System.out.printf(Locale.US,
                    "Coseno >= %.2f : %d%n", soglia, numero);
        }
        for (int posizione : new int[]{1, 2, 3, 10, 20, 50, 100, 200, 300}) {
            if (posizione <= risultati.size()) {
                RisultatoRicercaAI r = risultati.get(posizione - 1);
                System.out.printf(Locale.US,
                        "POS %3d | COSENO %.4f | %s | %s%n",
                        posizione,
                        coseno(r),
                        r.chunk().getIdDocumento(),
                        r.chunk().getTitolo());
            }
        }
    }

    private static double coseno(RisultatoRicercaAI r) {
        return r.score() * 2.0 - 1.0;
    }
}
