package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.util.List;
import java.util.Objects;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestRicercaArticoliAI {

    private record CasoTest(
            String idDocumento,
            String articolo,
            EsitoArticoloAI esitoAtteso,
            Integer idParteAtteso) {

    }

    public static void main(String[] args) throws Exception {
        verificaNormalizzazione();
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            RicercaArticoliAI motore = new RicercaArticoliAI(client);
            List<CasoTest> casi = List.of(
                    new CasoTest("NORMATIVA:102274", "12", EsitoArticoloAI.TROVATO, 102286),
                    new CasoTest("NORMATIVA:102274", "Articolo 12", EsitoArticoloAI.TROVATO, 102286),
                    new CasoTest("NORMATIVA:102274", "art. 12, comma 2", EsitoArticoloAI.TROVATO, 102286),
                    new CasoTest("NORMATIVA:102274", "0012", EsitoArticoloAI.TROVATO, 102286),
                    new CasoTest("NORMATIVA:102274", "1", EsitoArticoloAI.TROVATO, 102275),
                    new CasoTest("NORMATIVA:102274", "30", EsitoArticoloAI.TROVATO, 102304),
                    new CasoTest("NORMATIVA:102274", "99999", EsitoArticoloAI.NON_TROVATO, null),
                    new CasoTest("NORMATIVA:999999999", "12", EsitoArticoloAI.DOCUMENTO_ASSENTE, null),
                    new CasoTest("GIURISPRUDENZA:125599", "12", EsitoArticoloAI.RIFERIMENTO_NON_VALIDO, null),
                    new CasoTest("NORMATIVA:102274", "articolo sconosciuto", EsitoArticoloAI.RIFERIMENTO_NON_VALIDO, null),
                    new CasoTest("NORMATIVA:99545", "7-bis", EsitoArticoloAI.TROVATO, 99553),
                    new CasoTest("NORMATIVA:99545", "41 bis", EsitoArticoloAI.TROVATO, 116259),
                    new CasoTest("NORMATIVA:99545", "147-ter", EsitoArticoloAI.TROVATO, 116307),
                    new CasoTest("NORMATIVA:99545", "147 quater", EsitoArticoloAI.TROVATO, 116308),
                    new CasoTest("NORMATIVA:99545", "147-quinquies", EsitoArticoloAI.TROVATO, 116309),
                    new CasoTest("NORMATIVA:99545", "243-bis", EsitoArticoloAI.TROVATO, 116312),
                    new CasoTest("NORMATIVA:100389", "17-bis", EsitoArticoloAI.TROVATO, 111986),
                    new CasoTest("NORMATIVA:100543", "5 quater", EsitoArticoloAI.TROVATO, 120606),
                    new CasoTest("NORMATIVA:99545", "99999-bis", EsitoArticoloAI.NON_TROVATO, null));
            int superati = 0;
            long start = System.currentTimeMillis();
            for (CasoTest caso : casi) {
                RisultatoArticoloAI risultato = motore.cerca(
                        caso.idDocumento(), caso.articolo());
                boolean corretto = verifica(caso, risultato);
                if (corretto) {
                    superati++;
                }
            }
            System.out.println("\n========== RISULTATO TEST ARTICOLI ==========");
            System.out.println("TEST TOTALI: " + casi.size());
            System.out.println("TEST SUPERATI: " + superati);
            System.out.println("TEST FALLITI: " + (casi.size() - superati));
            System.out.println("TEMPO COMPLESSIVO: " + (System.currentTimeMillis() - start) + " ms");
            if (superati != casi.size()) {
                throw new IllegalStateException("Alcuni test non sono stati superati");
            }
        }
    }

    private static boolean verifica(CasoTest caso, RisultatoArticoloAI risultato) {
        boolean corretto = risultato.esito() == caso.esitoAtteso();
        System.out.println("\n----------------------------------------");
        System.out.println("DOCUMENTO: " + caso.idDocumento());
        System.out.println("ARTICOLO RICHIESTO: " + caso.articolo());
        System.out.println("ARTICOLO NORMALIZZATO: " + risultato.articoloNormalizzato());
        System.out.println("ESITO ATTESO: " + caso.esitoAtteso());
        System.out.println("ESITO OTTENUTO: " + risultato.esito());
        if (caso.idParteAtteso() != null) {
            corretto = corretto && risultato.parti().size() == 1;
            if (risultato.parti().size() == 1) {
                ParteDocumentoAI parte = risultato.parti().get(0);
                corretto = corretto
                        && Objects.equals(parte.getIdParte(), caso.idParteAtteso())
                        && parte.getTesto() != null
                        && !parte.getTesto().isBlank();
            }
        } else {
            corretto = corretto && risultato.parti().isEmpty();
        }
        for (ParteDocumentoAI parte : risultato.parti()) {
            System.out.println("ID PARTE: " + parte.getIdParte());
            System.out.println("TITOLO: " + parte.getTitolo());
            String testo = parte.getTesto();
            System.out.println("CARATTERI: " + (testo == null ? 0 : testo.length()));
            if (testo != null) {
                System.out.println("ANTEPRIMA: " + testo.substring(0, Math.min(250, testo.length())));
            }
        }
        System.out.println("TEST: " + (corretto ? "SUPERATO" : "FALLITO"));
        return corretto;
    }

    private static void verificaNormalizzazione() {
        System.out.println("========== NORMALIZZAZIONE ARTICOLI ==========");
        verificaNormalizzazione("12", "12");
        verificaNormalizzazione("Articolo 12", "12");
        verificaNormalizzazione("art. 12", "12");
        verificaNormalizzazione("Art. 12-bis", "12-bis");
        verificaNormalizzazione("Articolo 12 bis", "12-bis");
        verificaNormalizzazione("Articolo 12–bis", "12-bis");
        verificaNormalizzazione("Art. 12 TER", "12-ter");
        verificaNormalizzazione("Articolo 12 quater", "12-quater");
        verificaNormalizzazione("Articolo 12 quinquies", "12-quinquies");
        verificaNormalizzazione("art. 12, comma 2", "12");
        verificaNormalizzazione("0012", "12");
        verificaNormalizzazione("Articolo 12 - Modalità di redazione", "12");
        verificaNormalizzazione("Allegato 12", null);
        verificaNormalizzazione("", null);
        verificaNormalizzazione(null, null);
        System.out.println("NORMALIZZAZIONE: 15/15 TEST SUPERATI");
    }

    private static void verificaNormalizzazione(String originale, String atteso) {
        String ottenuto = NormalizzatoreArticoliAI.normalizza(originale);
        boolean corretto = Objects.equals(atteso, ottenuto);
        System.out.println(originale + " -> " + ottenuto
                + " | " + (corretto ? "OK" : "ERRORE"));
        if (!corretto) {
            throw new IllegalStateException(
                    "Normalizzazione errata: " + originale
                    + " | Atteso: " + atteso
                    + " | Ottenuto: " + ottenuto);
        }
    }
}
