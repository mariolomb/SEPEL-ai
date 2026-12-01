package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.embedding.EmbeddingRequest;
import it.sepel.ai.indexing.ConfigurazioneChunking;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestMotoreRicercaAI {

    public static void main(String[] args) throws Exception {

        String domanda = "Quali sono i requisiti per il riconoscimento della cittadinanza italiana per discendenza?";

        //String domanda = "Quali sono i requisiti per il riconoscimento della cittadinanza italiana per discendenza?";
        TassonomiaSepelAI tassonomia = TestFactoryAI.caricaTassonomia();
        AnalizzatoreDomandaAI analizzatore = new AnalizzatoreDomandaAI("gpt-4o", tassonomia);
        AnalisiDomandaAI analisi = analizzatore.analizza(domanda);
        System.out.println("DOMANDA ORIGINALE: " + domanda);
        System.out.println("DOMANDA SEMANTICA: " + analisi.domandaSemantica());
        System.out.println("RICERCA TESTUALE: " + analisi.ricercaTestuale());
        System.out.println("CLASSIFICAZIONI AI: " + analisi.classificazioni());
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
                .input(List.of(analisi.domandaSemantica()))
                .build();
        List<Float> embedding = service.createEmbeddings(request).getData().get(0)
                .getEmbedding().stream().map(Double::floatValue).toList();
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            MotoreRicercaAI motore = new MotoreRicercaAI(client);
            System.out.println("\n========== RICERCA SENZA BOOST ==========");
            long startSenzaBoost = System.currentTimeMillis();
            Map<String, List<RisultatoRicercaAI>> senzaBoost
                    = motore.ricercaIbridaTutteTipologie(
                            analisi.ricercaTestuale(),
                            embedding,
                            List.of(),
                            List.of(),
                            List.of());
            long tempoSenzaBoost = System.currentTimeMillis() - startSenzaBoost;
            System.out.println("\n========== RICERCA CON BOOST ==========");
            long startConBoost = System.currentTimeMillis();
            Map<String, List<RisultatoRicercaAI>> conBoost
                    = motore.ricercaIbridaTutteTipologie(
                            analisi.ricercaTestuale(),
                            embedding,
                            List.of(),
                            List.of(),
                            analisi.classificazioni());
            long tempoConBoost = System.currentTimeMillis() - startConBoost;
            stampaRisultati("SENZA BOOST", senzaBoost);
            stampaRisultati("CON BOOST", conBoost);
            List<String> documentiTest = List.of(
                    "NORMATIVA:101965",
                    "NORMATIVA:127812",
                    "NORMATIVA:127709",
                    "PRASSI:127818",
                    "PRASSI:127868",
                    "ARTICOLO_FOCUS:42327",
                    "ARTICOLO_FOCUS:42617",
                    "ARTICOLO_FOCUS:44987",
                    "QUESITO:703417",
                    "QUESITO:703722",
                    "QUESITO:703173",
                    "QUESITO:705294");
            System.out.println("\n========== CONFRONTO BOOST ==========");
            System.out.printf("%-30s | %12s | %12s | %s%n",
                    "DOCUMENTO", "SENZA BOOST", "CON BOOST", "VARIAZIONE");
            for (String id : documentiTest) {
                int prima = posizione(senzaBoost, id);
                int dopo = posizione(conBoost, id);
                System.out.printf("%-30s | %12s | %12s | %s%n",
                        id,
                        formattaPosizione(prima),
                        formattaPosizione(dopo),
                        variazione(prima, dopo));
            }
            System.out.println("\n========== PRESTAZIONI ==========");
            System.out.println("TEMPO SENZA BOOST: " + tempoSenzaBoost + " ms");
            System.out.println("TEMPO CON BOOST: " + tempoConBoost + " ms");
            System.out.println("CLASSIFICAZIONI AI: " + analisi.classificazioni());
        }
    }

    private static void stampaRisultati(String intestazione,
            Map<String, List<RisultatoRicercaAI>> risultati) {
        System.out.println("\n========================================");
        System.out.println(intestazione);
        System.out.println("========================================");
        int totale = 0;
        for (Map.Entry<String, List<RisultatoRicercaAI>> entry : risultati.entrySet()) {
            System.out.println("\n========== " + entry.getKey() + " ==========");
            for (RisultatoRicercaAI risultato : entry.getValue()) {
                DocumentoChunk c = risultato.chunk();
                System.out.printf("%02d | %.6f | %s | %s | %s | chunk %d | %s%n",
                        risultato.posizione(),
                        risultato.score(),
                        risultato.canale(),
                        c.getIdDocumento(),
                        c.getData(),
                        c.getNumeroChunk(),
                        c.getTitolo().replaceAll("\\s+", " "));
                totale++;
            }
        }
        System.out.println("\nDOCUMENTI RECUPERATI: " + totale);
    }

    private static int posizione(Map<String, List<RisultatoRicercaAI>> risultati,
            String idDocumento) {
        for (List<RisultatoRicercaAI> lista : risultati.values()) {
            for (RisultatoRicercaAI r : lista) {
                if (idDocumento.equals(r.chunk().getIdDocumento())) {
                    return r.posizione();
                }
            }
        }
        return -1;
    }

    private static String formattaPosizione(int posizione) {
        return posizione < 0 ? "ASSENTE" : String.valueOf(posizione);
    }

    private static String variazione(int prima, int dopo) {
        if (prima < 0 && dopo < 0) {
            return "ASSENTE";
        }
        if (prima < 0) {
            return "RECUPERATO";
        }
        if (dopo < 0) {
            return "PERSO";
        }
        int differenza = prima - dopo;
        if (differenza > 0) {
            return "MIGLIORA +" + differenza;
        }
        if (differenza < 0) {
            return "PEGGIORA " + differenza;
        }
        return "INVARIATO";
    }
}
