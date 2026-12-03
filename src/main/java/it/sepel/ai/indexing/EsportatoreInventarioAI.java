package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.sepel.shared.ai.ImprontaDocumentoAI;
import it.sepel.shared.ai.ImprontaDocumentoAI.Impronte;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class EsportatoreInventarioAI {

    private static final String INDICE = "sepel_documenti_v1";
    private static final int DIMENSIONE_PAGINA = 200;
    private static final ObjectMapper mapper = new ObjectMapper();
    private final ElasticsearchClient client;

    public EsportatoreInventarioAI(ElasticsearchClient client) {
        this.client = client;
    }

    public record VoceInventario(
            String idDocumento,
            Integer idContenuto,
            String tipoContenuto,
            String hashTesto,
            String hashClassificazioni,
            String hashMetadati) {

    }

    public void esporta(Path destinazione) throws Exception {
        Path output = destinazione.toAbsolutePath();
        if (Files.exists(output)) {
            throw new IllegalStateException("File di destinazione gia esistente: " + output);
        }
        Files.createDirectories(output.getParent());
        Path temporaneo = Files.createTempFile(output.getParent(), "inventario_ai_", ".tmp");
        long start = System.currentTimeMillis();
        String pitId = null;
        long totaleAtteso = -1;
        long esportati = 0;
        Set<String> identificativi = new HashSet<>();
        Map<String, Integer> conteggi = new TreeMap<>();
        boolean completato = false;
        try {
            pitId = client.openPointInTime(r -> r
                    .index(INDICE)
                    .keepAlive(t -> t.time("5m"))).id();
            List<FieldValue> ultimoSort = null;
            try (BufferedWriter writer = Files.newBufferedWriter(
                    temporaneo, StandardCharsets.UTF_8)) {
                while (true) {
                    final String pitCorrente = pitId;
                    final List<FieldValue> searchAfter = ultimoSort;
                    SearchResponse<JsonNode> response = client.search(s -> {
                        s.pit(p -> p.id(pitCorrente)
                                .keepAlive(t -> t.time("5m")));
                        s.size(DIMENSIONE_PAGINA);
                        s.trackTotalHits(t -> t.enabled(true));
                        s.sort(o -> o.field(f -> f
                                .field("_shard_doc")
                                .order(SortOrder.Asc)));
                        s.source(src -> src.filter(f -> f.includes(
                                "idDocumento",
                                "idContenuto",
                                "tipoContenuto",
                                "titolo",
                                "sottotitolo",
                                "autore",
                                "data",
                                "versioneFormato",
                                "testo",
                                "parti",
                                "classificazioni")));
                        if (searchAfter != null) {
                            s.searchAfter(searchAfter);
                        }
                        return s;
                    }, JsonNode.class);
                    if (response.pitId() != null) {
                        pitId = response.pitId();
                    }
                    if (response.timedOut()
                            || response.shards().failed().intValue() > 0) {
                        throw new IllegalStateException("Risposta Elasticsearch incompleta");
                    }
                    if (response.hits().total() == null) {
                        throw new IllegalStateException("Conteggio documenti mancante");
                    }
                    long totale = response.hits().total().value();
                    if (totaleAtteso == -1) {
                        totaleAtteso = totale;
                        System.out.println("DOCUMENTI DA ESPORTARE: " + totaleAtteso);
                    } else if (totale != totaleAtteso) {
                        throw new IllegalStateException("Conteggio PIT non coerente");
                    }
                    List<Hit<JsonNode>> hits = response.hits().hits();
                    if (hits.isEmpty()) {
                        break;
                    }
                    for (Hit<JsonNode> hit : hits) {
                        JsonNode documento = hit.source();
                        if (documento == null) {
                            throw new IllegalStateException("Documento senza source: " + hit.id());
                        }
                        String id = documento.path("idDocumento").asText();
                        String tipo = documento.path("tipoContenuto").asText();
                        int idContenuto = documento.path("idContenuto").asInt();
                        if (id.isBlank() || tipo.isBlank() || idContenuto <= 0
                                || !id.equals(hit.id())
                                || !id.equals(tipo + ":" + idContenuto)) {
                            throw new IllegalStateException("Identificativo non coerente: " + hit.id());
                        }
                        if (!identificativi.add(id)) {
                            throw new IllegalStateException("Documento duplicato: " + id);
                        }
                        Impronte impronte = ImprontaDocumentoAI.calcola(documento);
                        VoceInventario voce = new VoceInventario(
                                id,
                                idContenuto,
                                tipo,
                                impronte.hashTesto(),
                                impronte.hashClassificazioni(),
                                impronte.hashMetadati());
                        writer.write(mapper.writeValueAsString(voce));
                        writer.newLine();
                        esportati++;
                        conteggi.merge(tipo, 1, Integer::sum);
                        if (esportati % 1000 == 0) {
                            System.out.println("ESPORTATI: " + esportati + " / " + totaleAtteso);
                        }
                    }
                    ultimoSort = hits.get(hits.size() - 1).sort();
                    if (ultimoSort == null || ultimoSort.isEmpty()) {
                        throw new IllegalStateException("Valori search_after mancanti");
                    }
                }
            }
            if (esportati != totaleAtteso || esportati == 0) {
                throw new IllegalStateException(
                        "Esportazione incompleta: " + esportati + " / " + totaleAtteso);
            }
            Files.move(temporaneo, output, StandardCopyOption.ATOMIC_MOVE);
            completato = true;
        } finally {
            try {
                if (pitId != null) {
                    final String idDaChiudere = pitId;
                    client.closePointInTime(r -> r.id(idDaChiudere));
                }
            } finally {
                if (!completato) {
                    Files.deleteIfExists(temporaneo);
                }
            }
        }
        System.out.println("\n========== INVENTARIO COMPLETATO ==========");
        System.out.println("INDICE: " + INDICE);
        System.out.println("DOCUMENTI: " + esportati);
        conteggi.forEach((tipo, numero)
                -> System.out.printf("%-25s %d%n", tipo, numero));
        System.out.println("FILE: " + output);
        System.out.println("DIMENSIONE BYTE: " + Files.size(output));
        System.out.println("TEMPO MS: " + (System.currentTimeMillis() - start));
        System.out.println("DATA: " + Instant.now());
    }

    public static void main(String[] args) throws Exception {
        Path destinazione = args.length > 0
                ? Path.of(args[0])
                : Path.of(System.getProperty("user.home"),
                        "inventario_sepel_ai.jsonl");
        RestClient restClient = RestClient.builder(
                new HttpHost("localhost", 9200, "http")).build();
        try (RestClientTransport transport = new RestClientTransport(
                restClient, new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            System.out.println("NODO: " + client.info().name());
            System.out.println("CLUSTER: " + client.info().clusterUuid());
            new EsportatoreInventarioAI(client).esporta(destinazione);
        }
    }
}
