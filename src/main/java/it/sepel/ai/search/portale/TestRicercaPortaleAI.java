package it.sepel.ai.search.portale;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.search.*;
import it.sepel.ai.openai.OpenAIManager;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestRicercaPortaleAI {

    private static final String DOMANDA = "Attribuzione del cognome ai figli dopo la sentenza della Corte costituzionale 131 del 2022";

    public static void main(String[] args) throws Exception {
        String apiKey = System.getenv("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Variabile OPENAI_API_KEY non impostata");
        }
        System.setProperty("OPENAI_API_KEY", apiKey);
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            OpenAIManager openAIManager = new OpenAIManager();
            CacheRicercaPortaleAI cache = new CacheRicercaPortaleAI();
            RicercaPortaleAI ricerca = new RicercaPortaleAI(
                    testo -> openAIManager.generateEmbedding(testo).stream()
                            .map(Double::floatValue).toList(),
                    new MotoreRicercaAI(client),
                    new CaricatoreMetadatiAI(client),
                    cache);
            for (String modalita : List.of("TEXT", "SEMANTIC", "HYBRID")) {
                esegui(ricerca, DOMANDA, modalita, "QUESITO", "SCORE", 0);
            }
            esegui(ricerca, DOMANDA, "HYBRID", "ARTICOLO_RIVISTA", "SCORE", 0);
            esegui(ricerca, DOMANDA, "HYBRID", "ARTICOLO_FOCUS", "SCORE", 0);
            esegui(ricerca, DOMANDA, "HYBRID", "QUESITO", "SCORE", 1);
            esegui(ricerca, DOMANDA, "HYBRID", "QUESITO", "DATA", 0);
            System.out.println("RICERCHE IN CACHE: " + cache.size());
            cache.invalidaTutto();
            System.out.println("CACHE DOPO INVALIDAZIONE: " + cache.size());
            esegui(ricerca, DOMANDA, "HYBRID", "QUESITO", "SCORE", 0);
        }
    }

    private static void esegui(RicercaPortaleAI ricerca, String domanda,
            String modalita, String tipo, String ordinamento, int pagina) throws Exception {
        System.out.println("\n============================================================");
        System.out.println("MODALITA: " + modalita);
        System.out.println("TIPO: " + tipo);
        System.out.println("ORDINAMENTO: " + ordinamento);
        System.out.println("PAGINA RICHIESTA: " + pagina);
        RichiestaRicercaPortaleAI richiesta = new RichiestaRicercaPortaleAI(
                domanda, modalita, tipo, ordinamento, pagina, 10);
        RisultatoRicercaPortaleAI r = ricerca.cerca(richiesta);
        System.out.println("TEMPO: " + r.tempoRicerca() + " ms");
        System.out.println("TOTALE DOCUMENTI: " + r.totalRecordsCount());
        System.out.println("TOTALE PAGINE: " + r.totalPagesCount());
        System.out.println("PAGINA EFFETTIVA: " + r.pageIdx());
        System.out.println("RISULTATI LIMITATI: " + r.risultatiLimitati());
        System.out.println("CONTEGGI PER TIPOLOGIA:");
        r.conteggi().forEach((k, v) -> System.out.println("  " + k + ": " + v));
        System.out.println("\nDOCUMENTI:");
        int posizione = r.pageIdx() * 10 + 1;
        for (DocumentoRicercaPortaleAI d : r.records()) {
            System.out.printf(Locale.ROOT,
                    "%3d | %-25s | %-12s | %10.6f | %s%n",
                    posizione++,
                    d.idDocumento(),
                    d.data(),
                    d.score(),
                    d.titolo());
        }
        verifica(r, tipo, ordinamento, 10);
        System.out.println("============================================================");
    }

    private static void verifica(RisultatoRicercaPortaleAI r,
            String tipo, String ordinamento, int count) {
        Set<String> ids = new HashSet<>();
        boolean duplicati = false;
        boolean tipoErrato = false;
        boolean ordineErrato = false;
        String dataPrecedente = null;
        boolean dataAssente = false;
        for (DocumentoRicercaPortaleAI d : r.records()) {
            if (!ids.add(d.idDocumento())) {
                duplicati = true;
            }
            if (!tipo.equals(d.tipoContenuto())) {
                tipoErrato = true;
            }
            if ("DATA".equals(ordinamento)) {
                if (d.data() == null) {
                    dataAssente = true;
                } else {
                    if (dataAssente || (dataPrecedente != null
                            && d.data().compareTo(dataPrecedente) > 0)) {
                        ordineErrato = true;
                    }
                    dataPrecedente = d.data();
                }
            }
        }
        int pagineAttese = (r.totalRecordsCount() + count - 1) / count;
        int recordAttesi = Math.min(count,
                Math.max(0, r.totalRecordsCount() - r.pageIdx() * count));
        System.out.println("\nVERIFICHE:");
        verificaEsito("Assenza duplicati", !duplicati);
        verificaEsito("Tipologia corretta", !tipoErrato);
        verificaEsito("Numero record pagina", r.records().size() == recordAttesi);
        verificaEsito("Numero pagine", r.totalPagesCount() == pagineAttese);
        verificaEsito("Conteggio coerente",
                r.conteggi().getOrDefault(tipo, 0L) == r.totalRecordsCount());
        verificaEsito("Ordinamento data", !ordineErrato);
        verificaEsito("Metadati presenti", r.records().stream().allMatch(
                d -> d.idContenuto() != null
                && d.titolo() != null && !d.titolo().isBlank()));
    }

    private static void verificaEsito(String descrizione, boolean ok) {
        System.out.println((ok ? "[OK] " : "[ERRORE] ") + descrizione);
    }
}
