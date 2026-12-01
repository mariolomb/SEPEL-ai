package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.indexing.IndexManagerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestDeduplicazioneMassivaAI {

    public static void main(String[] args) throws Exception {
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            long start = System.currentTimeMillis();
            List<DocumentoAI> documenti = caricaDocumenti(client);
            DeduplicatoreFontiAI deduplicatore = new DeduplicatoreFontiAI();
            List<GruppoFontiAI> gruppi = deduplicatore.raggruppa(documenti);
            analizza(documenti, gruppi);
            System.out.println("TEMPO COMPLESSIVO: "
                    + (System.currentTimeMillis() - start) + " ms");
        }
    }

    private static List<DocumentoAI> caricaDocumenti(ElasticsearchClient client) throws Exception {
        List<DocumentoAI> documenti = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (String tipo : List.of("NORMATIVA", "GIURISPRUDENZA", "PRASSI")) {
            SearchResponse<DocumentoAI> response = client.search(s -> s
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .size(10000)
                    .trackTotalHits(t -> t.enabled(true))
                    .query(q -> q.term(t -> t
                            .field("tipoContenuto")
                            .value(tipo)))
                    .source(src -> src.filter(f -> f.includes(
                            "idDocumento",
                            "idContenuto",
                            "tipoContenuto",
                            "titolo",
                            "data",
                            "idNaturaAtto",
                            "naturaAtto",
                            "numeroAtto",
                            "numeroAttoNormalizzato",
                            "annoAtto",
                            "idOrgano",
                            "organo",
                            "idRegione"))),
                    DocumentoAI.class);
            if (response.timedOut() || response.shards().failed().intValue() > 0) {
                throw new IllegalStateException("Ricerca incompleta: " + tipo);
            }
            if (response.hits().total() == null
                    || response.hits().total().value() != response.hits().hits().size()) {
                throw new IllegalStateException("Documenti non recuperati integralmente: " + tipo);
            }
            for (Hit<DocumentoAI> hit : response.hits().hits()) {
                DocumentoAI d = hit.source();
                if (d == null || !hit.id().equals(d.getIdDocumento())) {
                    throw new IllegalStateException("Documento non valido");
                }
                if (!ids.add(d.getIdDocumento())) {
                    throw new IllegalStateException("ID duplicato: " + d.getIdDocumento());
                }
                documenti.add(d);
            }
            System.out.println("CARICATI " + tipo + ": " + response.hits().hits().size());
        }
        return documenti;
    }

    private static void analizza(List<DocumentoAI> documenti, List<GruppoFontiAI> gruppi) {
        Map<String, Integer> documentiPerTipo = new TreeMap<>();
        Map<String, Integer> fontiPerTipo = new TreeMap<>();
        Map<String, Integer> gruppiMultipliPerTipo = new TreeMap<>();
        Map<String, Integer> alternativePerTipo = new TreeMap<>();
        Map<String, Integer> gruppiPerOrgano = new TreeMap<>();
        Set<String> idsOriginali = new HashSet<>();
        Set<String> idsConservati = new HashSet<>();
        int conChiaveGiuridica = 0;
        int conChiaveDocumentale = 0;
        for (DocumentoAI d : documenti) {
            documentiPerTipo.merge(d.getTipoContenuto(), 1, Integer::sum);
            idsOriginali.add(d.getIdDocumento());
            if (IdentitaGiuridicaAI.generaChiave(d).startsWith("DOCUMENTO:")) {
                conChiaveDocumentale++;
            } else {
                conChiaveGiuridica++;
            }
        }
        System.out.println("\n========== GRUPPI CON VERSIONI ALTERNATIVE ==========");
        for (GruppoFontiAI gruppo : gruppi) {
            DocumentoAI principale = gruppo.principale();
            String tipo = principale.getTipoContenuto();
            fontiPerTipo.merge(tipo, 1, Integer::sum);
            if (!idsConservati.add(principale.getIdDocumento())) {
                throw new IllegalStateException("Documento ripetuto nei gruppi");
            }
            for (DocumentoAI alternativa : gruppo.alternative()) {
                if (!idsConservati.add(alternativa.getIdDocumento())) {
                    throw new IllegalStateException("Alternativa ripetuta nei gruppi");
                }
            }
            if (!gruppo.haAlternative()) {
                continue;
            }
            gruppiMultipliPerTipo.merge(tipo, 1, Integer::sum);
            alternativePerTipo.merge(tipo, gruppo.alternative().size(), Integer::sum);
            if ("GIURISPRUDENZA".equals(tipo)) {
                String organo = principale.getOrgano() == null
                        ? "SCONOSCIUTO" : principale.getOrgano();
                gruppiPerOrgano.merge(organo, 1, Integer::sum);
            }
            System.out.println("\nCHIAVE: " + gruppo.chiaveGiuridica());
            System.out.println("VERSIONI: " + gruppo.numeroVersioni());
            stampaDocumento("PRINCIPALE", principale);
            for (DocumentoAI alternativa : gruppo.alternative()) {
                stampaDocumento("ALTERNATIVA", alternativa);
            }
        }
        if (!idsOriginali.equals(idsConservati)) {
            throw new IllegalStateException("Documenti persi durante il raggruppamento");
        }
        System.out.println("\n========== DISTRIBUZIONE PER TIPOLOGIA ==========");
        for (String tipo : documentiPerTipo.keySet()) {
            System.out.println(tipo
                    + " | DOCUMENTI: " + documentiPerTipo.get(tipo)
                    + " | FONTI: " + fontiPerTipo.getOrDefault(tipo, 0)
                    + " | GRUPPI MULTIPLI: " + gruppiMultipliPerTipo.getOrDefault(tipo, 0)
                    + " | ALTERNATIVE: " + alternativePerTipo.getOrDefault(tipo, 0));
        }
        System.out.println("\n========== GRUPPI MULTIPLI PER ORGANO ==========");
        gruppiPerOrgano.forEach((organo, numero)
                -> System.out.println(organo + ": " + numero));
        System.out.println("\n========== RIEPILOGO GENERALE ==========");
        System.out.println("DOCUMENTI ORIGINALI: " + documenti.size());
        System.out.println("DOCUMENTI CON CHIAVE GIURIDICA: " + conChiaveGiuridica);
        System.out.println("DOCUMENTI CON SOLA CHIAVE DOCUMENTALE: " + conChiaveDocumentale);
        System.out.println("FONTI DISTINTE: " + gruppi.size());
        System.out.println("FONTI CON VERSIONI ALTERNATIVE: "
                + gruppi.stream().filter(GruppoFontiAI::haAlternative).count());
        System.out.println("VERSIONI ALTERNATIVE TOTALI: "
                + gruppi.stream().mapToInt(g -> g.alternative().size()).sum());
        System.out.println("DOCUMENTI CONSERVATI: " + idsConservati.size());
        System.out.println("DOCUMENTI PERSI: 0");
    }

    private static void stampaDocumento(String ruolo, DocumentoAI d) {
        System.out.println(ruolo + ": "
                + d.getIdDocumento() + " | " + d.getTitolo());
    }
}
