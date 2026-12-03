package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.indexing.domain.ClassificazioneAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import it.sepel.ai.mapper.ApplicationMapper;
import it.sepel.ai.search.portale.CacheRicercaPortaleAI;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Objects;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestIndicizzatoreIncrementaleAI {

    private static final Integer ID_CONTENUTO = Integer.MAX_VALUE;
    private static final String TIPO = "QUESITO";
    private static final String ID_DOCUMENTO = TIPO + ":" + ID_CONTENUTO;
    private static int testSuperati = 0;
    private static int testFalliti = 0;

    public static void main(String[] args) throws Exception {
        String apiKey = System.getProperty("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getenv("OPENAI_API_KEY");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OPENAI_API_KEY non configurata");
        }
        System.setProperty("OPENAI_API_KEY", apiKey);
        RestClient restClient = RestClient.builder(
                new HttpHost("localhost", 9200, "http")).build();
        try (RestClientTransport transport = new RestClientTransport(
                restClient, new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            String clusterUuid = client.info().clusterUuid();
            System.out.println("CLUSTER UUID: " + clusterUuid);
            if (!"yuL1bdx3Tpez7iPO0buCPw".equals(clusterUuid)) {
                throw new IllegalStateException("Cluster locale non riconosciuto");
            }
            if (esisteDocumento(client) || contaChunks(client) != 0) {
                throw new IllegalStateException("Identificativo di test già utilizzato");
            }
            long documentiIniziali = contaIndice(client, IndexManagerAI.INDICE_DOCUMENTI);
            long chunksIniziali = contaIndice(client, IndexManagerAI.INDICE_CHUNKS);
            System.out.println("DOCUMENTI INIZIALI: " + documentiIniziali);
            System.out.println("CHUNK INIZIALI: " + chunksIniziali);
            ApplicationMapper mapper = (ApplicationMapper) Proxy.newProxyInstance(
                    ApplicationMapper.class.getClassLoader(),
                    new Class<?>[]{ApplicationMapper.class},
                    (proxy, method, params) -> {
                        throw new UnsupportedOperationException(
                                "Accesso MySQL non previsto: " + method.getName());
                    });
            GeneratoreEmbeddingTest generatore = new GeneratoreEmbeddingTest();
            ChunkerAI chunker = new ChunkerAI(new TokenizerAI());
            CacheRicercaPortaleAI cache = new CacheRicercaPortaleAI();
            IndicizzatoreIncrementaleAI indicizzatore
                    = new IndicizzatoreIncrementaleAI(
                            client, mapper, chunker, generatore, cache);
            DocumentoAI documento = creaDocumento();
            try {
                System.out.println("\n========== TEST 1: INSERIMENTO ==========");
                generatore.azzera();
                indicizzatore.indicizza(documento);
                long numeroChunks = contaChunks(client);
                verifica("Documento presente", esisteDocumento(client));
                verifica("Creati più chunk", numeroChunks > 1);
                verifica("Embedding generati",
                        generatore.getNumeroEmbedding() == numeroChunks);
                Map<String, List<Double>> vettoriOriginali = caricaVettori(client);
                System.out.println("\n========== TEST 2: RIPETIZIONE ==========");
                generatore.azzera();
                indicizzatore.indicizza(documento);
                verifica("Nessun nuovo embedding",
                        generatore.getNumeroEmbedding() == 0);
                verifica("Numero chunk invariato",
                        contaChunks(client) == numeroChunks);
                verifica("Vettori invariati",
                        vettoriOriginali.equals(caricaVettori(client)));
                System.out.println("\n========== TEST 3: RICLASSIFICAZIONE ==========");
                generatore.azzera();
                documento.setClassificazioni(List.of(creaClassificazione(2)));
                indicizzatore.indicizza(documento);
                verifica("Riclassificazione senza embedding",
                        generatore.getNumeroEmbedding() == 0);
                verifica("Vettori invariati",
                        vettoriOriginali.equals(caricaVettori(client)));
                DocumentoAI salvato = caricaDocumento(client);
                verifica("Classificazione documento aggiornata",
                        salvato.getClassificazioni().get(0).getIdMateria() == 2);
                verifica("Classificazione chunk aggiornata",
                        caricaChunks(client).stream().allMatch(c
                                -> c.getIdMaterie().contains(2)
                                && !c.getIdMaterie().contains(1)));
                System.out.println("\n========== TEST 4: MODIFICA TESTO ==========");
                generatore.azzera();
                documento.setTesto(documento.getTesto()
                        + "\n\nUlteriore paragrafo modificato per il collaudo.");
                indicizzatore.indicizza(documento);
                verifica("Nuovi embedding generati",
                        generatore.getNumeroEmbedding() > 0);
                verifica("Alcuni embedding riutilizzati",
                        generatore.getNumeroEmbedding() < contaChunks(client));
                verifica("Testo aggiornato",
                        Objects.equals(documento.getTesto(),
                                caricaDocumento(client).getTesto()));
                System.out.println("\n========== TEST 5: RIDUZIONE TESTO ==========");
                generatore.azzera();
                documento.setTesto("Documento sintetico per il test di indicizzazione.");
                indicizzatore.indicizza(documento);
                verifica("Un solo chunk residuo", contaChunks(client) == 1);
                verifica("Totale chunk aggiornato",
                        caricaChunks(client).get(0).getTotaleChunk() == 1);
                System.out.println("\n========== TEST 6: CANCELLAZIONE ==========");
                generatore.azzera();
                indicizzatore.cancella(TIPO, ID_CONTENUTO);
                verifica("Documento cancellato", !esisteDocumento(client));
                verifica("Chunk cancellati", contaChunks(client) == 0);
                verifica("Nessun embedding generato",
                        generatore.getNumeroEmbedding() == 0);
                System.out.println("\n========== TEST 7: RIPETIZIONE DELETE ==========");
                indicizzatore.cancella(TIPO, ID_CONTENUTO);
                verifica("Documento assente", !esisteDocumento(client));
                verifica("Nessun chunk residuo", contaChunks(client) == 0);
            } finally {
                System.out.println("\n========== PULIZIA FINALE ==========");
                indicizzatore.cancella(TIPO, ID_CONTENUTO);
                long documentiFinali = contaIndice(client, IndexManagerAI.INDICE_DOCUMENTI);
                long chunksFinali = contaIndice(client, IndexManagerAI.INDICE_CHUNKS);
                verifica("Conteggio documenti ripristinato",
                        documentiFinali == documentiIniziali);
                verifica("Conteggio chunk ripristinato",
                        chunksFinali == chunksIniziali);
                System.out.println("DOCUMENTI FINALI: " + documentiFinali);
                System.out.println("CHUNK FINALI: " + chunksFinali);
                System.out.println("\n========== RISULTATO ==========");
                System.out.println("TEST SUPERATI: " + testSuperati);
                System.out.println("TEST FALLITI: " + testFalliti);
            }
            if (testFalliti > 0) {
                throw new IllegalStateException("Alcuni test non sono stati superati");
            }
        }
    }

    private static DocumentoAI creaDocumento() {
        DocumentoAI d = new DocumentoAI();
        d.setIdDocumento(ID_DOCUMENTO);
        d.setIdContenuto(ID_CONTENUTO);
        d.setTipoContenuto(TIPO);
        d.setTitolo("DOCUMENTO SINTETICO TEST INDICIZZAZIONE INCREMENTALE");
        d.setData("2026-12-02");
        d.setClassificazioni(List.of(creaClassificazione(1)));
        StringBuilder testo = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            testo.append("Paragrafo di prova numero ").append(i)
                    .append(". Questo documento contiene esclusivamente testo sintetico ")
                    .append("per verificare il corretto funzionamento dell'indicizzazione ")
                    .append("incrementale e il riutilizzo degli embedding.\n\n");
        }
        d.setTesto(testo.toString());
        return d;
    }

    private static ClassificazioneAI creaClassificazione(int idMateria) {
        ClassificazioneAI c = new ClassificazioneAI();
        c.setIdMateria(idMateria);
        c.setMateria("MATERIA TEST " + idMateria);
        c.setIdArgomento(1);
        c.setArgomento("ARGOMENTO TEST");
        c.setIdOggetto(1);
        c.setOggetto("OGGETTO TEST");
        return c;
    }

    private static boolean esisteDocumento(ElasticsearchClient client) throws Exception {
        return client.exists(e -> e
                .index(IndexManagerAI.INDICE_DOCUMENTI)
                .id(ID_DOCUMENTO)).value();
    }

    private static DocumentoAI caricaDocumento(ElasticsearchClient client) throws Exception {
        return client.get(g -> g
                .index(IndexManagerAI.INDICE_DOCUMENTI)
                .id(ID_DOCUMENTO), DocumentoAI.class).source();
    }

    private static long contaIndice(ElasticsearchClient client, String indice) throws Exception {
        var response = client.count(c -> c.index(indice));
        if (response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Conteggio incompleto: " + indice);
        }
        return response.count();
    }

    private static long contaChunks(ElasticsearchClient client) throws Exception {
        var response = client.count(c -> c
                .index(IndexManagerAI.INDICE_CHUNKS)
                .query(q -> q.term(t -> t
                        .field("idDocumento")
                        .value(ID_DOCUMENTO))));
        if (response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Conteggio chunk incompleto");
        }
        return response.count();
    }

    private static List<DocumentoChunk> caricaChunks(ElasticsearchClient client) throws Exception {
        SearchResponse<DocumentoChunk> response = client.search(s -> s
                .index(IndexManagerAI.INDICE_CHUNKS)
                .size(1000)
                .trackTotalHits(t -> t.enabled(true))
                .query(q -> q.term(t -> t
                        .field("idDocumento")
                        .value(ID_DOCUMENTO))),
                DocumentoChunk.class);
        if (response.timedOut()
                || response.shards().failed().intValue() > 0
                || response.hits().total() == null
                || response.hits().total().value() != response.hits().hits().size()) {
            throw new IllegalStateException("Recupero chunk incompleto");
        }
        List<DocumentoChunk> chunks = new ArrayList<>();
        response.hits().hits().forEach(h -> chunks.add(
                Objects.requireNonNull(h.source())));
        return chunks;
    }

    private static Map<String, List<Double>> caricaVettori(
            ElasticsearchClient client) throws Exception {
        Map<String, List<Double>> vettori = new HashMap<>();
        for (DocumentoChunk c : caricaChunks(client)) {
            vettori.put(c.getId(), c.getEmbedding());
        }
        return vettori;
    }

    private static void verifica(String descrizione, boolean esito) {
        if (esito) {
            testSuperati++;
            System.out.println("[OK] " + descrizione);
        } else {
            testFalliti++;
            System.out.println("[ERRORE] " + descrizione);
        }
    }

    private static class GeneratoreEmbeddingTest extends GeneratoreEmbeddingAI {

        private int numeroEmbedding;

        @Override
        public void generaEmbedding(List<DocumentoChunk> chunks) throws Exception {
            super.generaEmbedding(chunks);
            numeroEmbedding += chunks.size();
        }

        public void azzera() {
            numeroEmbedding = 0;
        }

        public int getNumeroEmbedding() {
            return numeroEmbedding;
        }
    }
}
