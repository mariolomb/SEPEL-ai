package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestRicercaRiferimentiAI {

    private record CasoTest(
            RiferimentoGiuridicoAI riferimento,
            EsitoRiferimentoAI esitoAtteso,
            Set<String> documentiAttesi) {

    }

    public static void main(String[] args) throws Exception {
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            RicercaRiferimentiAI motore = new RicercaRiferimentiAI(client);
            List<CasoTest> casi = creaCasiTest();
            int superati = 0;
            long start = System.currentTimeMillis();
            for (CasoTest caso : casi) {
                RisultatoRiferimentoAI risultato = motore.cerca(caso.riferimento());
                if (verifica(caso, risultato)) {
                    superati++;
                }
            }
            System.out.println("\n========== RISULTATO TEST ==========");
            System.out.println("TEST TOTALI: " + casi.size());
            System.out.println("TEST SUPERATI: " + superati);
            System.out.println("TEST FALLITI: " + (casi.size() - superati));
            System.out.println("TEMPO COMPLESSIVO: " + (System.currentTimeMillis() - start) + " ms");
            if (superati != casi.size()) {
                throw new IllegalStateException("Alcuni test non sono stati superati");
            }
        }
    }

    private static List<CasoTest> creaCasiTest() {
        return List.of(
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Legge 91/1992", "NORMATIVA", 9, null, null,
                                "91", 1992, null, null, null,
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("NORMATIVA:101965")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Articolo 12 del DPR 396/2000", "NORMATIVA", 8, null, null,
                                "396", 2000, null, null, "12",
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("NORMATIVA:102274")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Decreto legge 36/2025", "NORMATIVA", 4, null, null,
                                "36", 2025, null, null, null,
                                OrigineRiferimentoAI.INFERITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("NORMATIVA:127709")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Legge 74/2025", "NORMATIVA", 9, null, null,
                                "74", 2025, null, null, null,
                                OrigineRiferimentoAI.INFERITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("NORMATIVA:127812")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Corte Costituzionale 131/2022", "GIURISPRUDENZA", 1, 98750,
                                "Corte Costituzionale", "131", 2022, null, null, null,
                                OrigineRiferimentoAI.INFERITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("GIURISPRUDENZA:125599")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Corte Costituzionale 286/2016", "GIURISPRUDENZA", 1, 98750,
                                "Corte Costituzionale", "286", 2016, null, null, null,
                                OrigineRiferimentoAI.INFERITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("GIURISPRUDENZA:117700")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Ordinanza Corte Costituzionale 18/2021", "GIURISPRUDENZA", 2, 98750,
                                "Corte Costituzionale", "18", 2021, null, null, null,
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.MULTIPLO,
                        Set.of("GIURISPRUDENZA:124205", "GIURISPRUDENZA:124213", "GIURISPRUDENZA:124311")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Circolare 63/2022", "PRASSI", 1, null,
                                "Ministero dell'Interno", "63", 2022, null, null, null,
                                OrigineRiferimentoAI.INFERITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("PRASSI:125604")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Protocollo 0014489 del 01/06/2022", "PRASSI", null, null,
                                null, null, null, "2022-06-01", "0014489", null,
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("PRASSI:125604")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Circolare K.28.1 del 1991", "PRASSI", 1, null,
                                "Ministero dell'Interno", "k.28.1", 1991, null, null, null,
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("PRASSI:98279")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Legge 00091/1992", "NORMATIVA", 9, null, null,
                                "00091", 1992, null, null, null,
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.UNIVOCO,
                        Set.of("NORMATIVA:101965")),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Legge inesistente 999999/1992", "NORMATIVA", 9, null, null,
                                "999999", 1992, null, null, null,
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.NON_TROVATO,
                        Set.of()),
                new CasoTest(
                        new RiferimentoGiuridicoAI(
                                "Una sentenza della Corte Costituzionale", "GIURISPRUDENZA", 1, 98750,
                                "Corte Costituzionale", null, null, null, null, null,
                                OrigineRiferimentoAI.ESPLICITO),
                        EsitoRiferimentoAI.INSUFFICIENTE,
                        Set.of()));
    }

    private static boolean verifica(CasoTest caso, RisultatoRiferimentoAI risultato) {
        Set<String> ids = risultato.documenti().stream()
                .map(DocumentoAI::getIdDocumento)
                .collect(Collectors.toSet());
        boolean corretto = risultato.esito() == caso.esitoAtteso()
                && risultato.totaleRisultati() == caso.documentiAttesi().size()
                && ids.equals(caso.documentiAttesi());
        System.out.println("\n----------------------------------------");
        System.out.println("RIFERIMENTO: " + caso.riferimento().riferimentoOriginale());
        System.out.println("ORIGINE: " + caso.riferimento().origine());
        System.out.println("ESITO ATTESO: " + caso.esitoAtteso());
        System.out.println("ESITO OTTENUTO: " + risultato.esito());
        System.out.println("DOCUMENTI ATTESI: " + caso.documentiAttesi());
        System.out.println("DOCUMENTI OTTENUTI: " + ids);
        for (DocumentoAI d : risultato.documenti()) {
            System.out.println(d.getIdDocumento() + " | " + d.getTitolo());
        }
        System.out.println("TEST: " + (corretto ? "SUPERATO" : "FALLITO"));
        return corretto;
    }
}
