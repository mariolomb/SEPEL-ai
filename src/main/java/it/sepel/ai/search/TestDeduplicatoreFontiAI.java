package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.GetResponse;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.indexing.IndexManagerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestDeduplicatoreFontiAI {

    public static void main(String[] args) throws Exception {
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            DeduplicatoreFontiAI deduplicatore = new DeduplicatoreFontiAI();
            List<DocumentoAI> documenti = caricaDocumenti(client);
            System.out.println("========== DOCUMENTI ORIGINALI ==========");
            for (DocumentoAI d : documenti) {
                System.out.println(d.getIdDocumento() + " | "
                        + IdentitaGiuridicaAI.generaChiave(d)
                        + " | " + d.getTitolo());
            }
            long start = System.currentTimeMillis();
            List<GruppoFontiAI> gruppi = deduplicatore.raggruppa(documenti);
            long tempo = System.currentTimeMillis() - start;
            stampaGruppi(gruppi);
            verificaRisultati(documenti, gruppi);
            System.out.println("\n========== RISULTATO DEDUPLICAZIONE ==========");
            System.out.println("DOCUMENTI IN INGRESSO: " + documenti.size());
            System.out.println("DOCUMENTI DISTINTI: " + documenti.stream()
                    .map(DocumentoAI::getIdDocumento).distinct().count());
            System.out.println("FONTI GIURIDICHE DISTINTE: " + gruppi.size());
            System.out.println("FONTI CON ALTERNATIVE: " + gruppi.stream()
                    .filter(GruppoFontiAI::haAlternative).count());
            System.out.println("TEMPO DEDUPLICAZIONE: " + tempo + " ms");
            System.out.println("TUTTI I TEST SUPERATI");
        }
    }

    private static List<DocumentoAI> caricaDocumenti(ElasticsearchClient client) throws Exception {
        List<String> ids = List.of(
                "GIURISPRUDENZA:124205",
                "GIURISPRUDENZA:124213",
                "GIURISPRUDENZA:124311",
                "GIURISPRUDENZA:125599",
                "GIURISPRUDENZA:117700",
                "NORMATIVA:101965",
                "NORMATIVA:102274",
                "NORMATIVA:127709",
                "NORMATIVA:127812",
                "PRASSI:125604",
                "PRASSI:98279",
                "ARTICOLO_FOCUS:27579",
                "ARTICOLO_RIVISTA:28024",
                "GIURISPRUDENZA:125599",
                "NORMATIVA:101965",
                "PRASSI:125604");
        List<DocumentoAI> documenti = new ArrayList<>();
        for (String id : ids) {
            GetResponse<DocumentoAI> response = client.get(g -> g
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .id(id)
                    .sourceIncludes(
                            "idDocumento",
                            "idContenuto",
                            "tipoContenuto",
                            "titolo",
                            "data",
                            "idNaturaAtto",
                            "numeroAttoNormalizzato",
                            "annoAtto",
                            "idOrgano",
                            "idRegione"),
                    DocumentoAI.class);
            if (!response.found() || response.source() == null
                    || !id.equals(response.source().getIdDocumento())) {
                throw new IllegalStateException("Documento non valido o assente: " + id);
            }
            documenti.add(response.source());
        }
        return documenti;
    }

    private static void stampaGruppi(List<GruppoFontiAI> gruppi) {
        System.out.println("\n========== GRUPPI GIURIDICI ==========");
        for (GruppoFontiAI gruppo : gruppi) {
            System.out.println("\nCHIAVE: " + gruppo.chiaveGiuridica());
            System.out.println("VERSIONI: " + gruppo.numeroVersioni());
            System.out.println("PRINCIPALE: " + gruppo.principale().getIdDocumento()
                    + " | " + gruppo.principale().getTitolo());
            for (DocumentoAI alternativa : gruppo.alternative()) {
                System.out.println("ALTERNATIVA: " + alternativa.getIdDocumento()
                        + " | " + alternativa.getTitolo());
            }
        }
    }

    private static void verificaRisultati(
            List<DocumentoAI> originali, List<GruppoFontiAI> gruppi) {
        verifica(originali.size() == 16, "Numero documenti in ingresso");
        verifica(gruppi.size() == 11, "Numero fonti giuridiche distinte");
        verifica(gruppi.stream().filter(GruppoFontiAI::haAlternative).count() == 1,
                "Un solo gruppo con versioni alternative");
        GruppoFontiAI ordinanza = gruppi.stream()
                .filter(g -> g.principale().getIdDocumento().equals("GIURISPRUDENZA:124205"))
                .findFirst()
                .orElseThrow();
        verifica(ordinanza.numeroVersioni() == 3, "Ordinanza 18/2021: tre versioni");
        Set<String> alternative = ordinanza.alternative().stream()
                .map(DocumentoAI::getIdDocumento)
                .collect(Collectors.toSet());
        verifica(alternative.equals(Set.of(
                "GIURISPRUDENZA:124213",
                "GIURISPRUDENZA:124311")), "Versioni alternative corrette");
        Set<String> idsOriginali = originali.stream()
                .map(DocumentoAI::getIdDocumento)
                .collect(Collectors.toSet());
        List<String> idsConservati = new ArrayList<>();
        for (GruppoFontiAI gruppo : gruppi) {
            idsConservati.add(gruppo.principale().getIdDocumento());
            for (DocumentoAI alternativa : gruppo.alternative()) {
                idsConservati.add(alternativa.getIdDocumento());
            }
        }
        verifica(Set.copyOf(idsConservati).equals(idsOriginali),
                "Nessun documento originale perso");
        verifica(idsConservati.size() == idsOriginali.size(),
                "Nessun identificativo documentale ripetuto");
        verifica(new DeduplicatoreFontiAI().raggruppa(List.of()).isEmpty(),
                "Gestione lista vuota");
    }

    private static void verifica(boolean condizione, String descrizione) {
        System.out.println("TEST [" + descrizione + "]: "
                + (condizione ? "SUPERATO" : "FALLITO"));
        if (!condizione) {
            throw new IllegalStateException("Test fallito: " + descrizione);
        }
    }
}
