package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import it.sepel.ai.indexing.domain.MetadatiGiuridiciAI;
import it.sepel.ai.mapper.ApplicationMapper;
import it.sepel.ai.search.NormalizzatoreRiferimentiAI;
import it.sepel.ai.search.portale.CacheRicercaPortaleAI;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class IndicizzatoreIncrementaleAI {

    private static final Logger log = LoggerFactory.getLogger(IndicizzatoreIncrementaleAI.class);
    private static final int BATCH_CHUNKS = 200;
    private static final int MAX_CHUNKS_DOCUMENTO = 10000;
    private static final Set<String> TIPI_GIURIDICI = Set.of(
            "NORMATIVA", "GIURISPRUDENZA", "PRASSI");
    private static final Set<String> TIPI_CONTENUTO = Set.of(
            "NORMATIVA", "GIURISPRUDENZA", "PRASSI",
            "ARTICOLO_RIVISTA", "ARTICOLO_FOCUS",
            "QUESITO", "CORSO", "MODULO_GEMO");
    private final ElasticsearchClient client;
    private final ApplicationMapper mapper;
    private final ChunkerAI chunker;
    private final GeneratoreEmbeddingAI generatore;
    private final IndicizzatoreDocumentiAI indicizzatoreDocumenti;
    private final IndicizzatoreChunksAI indicizzatoreChunks;
    private final CacheRicercaPortaleAI cache;

    public IndicizzatoreIncrementaleAI(
            ElasticsearchClient client,
            ApplicationMapper mapper,
            ChunkerAI chunker,
            GeneratoreEmbeddingAI generatore,
            CacheRicercaPortaleAI cache) {
        this.client = Objects.requireNonNull(client);
        this.mapper = Objects.requireNonNull(mapper);
        this.chunker = Objects.requireNonNull(chunker);
        this.generatore = Objects.requireNonNull(generatore);
        this.cache = Objects.requireNonNull(cache);
        this.indicizzatoreDocumenti = new IndicizzatoreDocumentiAI(client);
        this.indicizzatoreChunks = new IndicizzatoreChunksAI(client);
    }

    public synchronized void indicizza(DocumentoAI documento) throws Exception {
        long start = System.currentTimeMillis();
        validaDocumento(documento);
        arricchisciMetadati(documento);
        String idDocumento = documento.getIdDocumento();
        List<DocumentoChunk> nuovi = chunker.creaChunks(documento);
        if (nuovi.size() > MAX_CHUNKS_DOCUMENTO) {
            throw new IllegalStateException("Troppi chunk: " + idDocumento);
        }
        client.indices().refresh(r -> r.index(IndexManagerAI.INDICE_CHUNKS));
        List<DocumentoChunk> precedenti = caricaChunks(idDocumento);
        Map<String, List<Double>> vettoriDisponibili = new HashMap<>();
        for (DocumentoChunk chunk : precedenti) {
            if (ConfigurazioneChunking.MODELLO_EMBEDDING.equals(chunk.getModelloEmbedding())
                    && vettoreValido(chunk.getEmbedding())) {
                vettoriDisponibili.putIfAbsent(
                        TestoEmbeddingAI.build(chunk), chunk.getEmbedding());
            }
        }
        List<DocumentoChunk> daGenerare = new ArrayList<>();
        int riutilizzati = 0;
        for (DocumentoChunk chunk : nuovi) {
            List<Double> embedding = vettoriDisponibili.get(
                    TestoEmbeddingAI.build(chunk));
            if (embedding != null) {
                chunk.setEmbedding(embedding);
                riutilizzati++;
            } else {
                daGenerare.add(chunk);
            }
        }
        generaEmbedding(daGenerare);
        for (DocumentoChunk chunk : nuovi) {
            if (!vettoreValido(chunk.getEmbedding())) {
                throw new IllegalStateException(
                        "Embedding non valido: " + chunk.getId());
            }
        }
        Set<String> nuoviIds = new HashSet<>();
        for (DocumentoChunk chunk : nuovi) {
            if (!nuoviIds.add(chunk.getId())) {
                throw new IllegalStateException("Chunk duplicato: " + chunk.getId());
            }
        }
        List<String> obsoleti = precedenti.stream()
                .map(DocumentoChunk::getId)
                .filter(id -> !nuoviIds.contains(id))
                .toList();
        log.info("AI UPSERT | documento [{}] | chunk precedenti [{}] | nuovi [{}] | embedding riutilizzati [{}] | generati [{}] | obsoleti [{}]",
                idDocumento, precedenti.size(), nuovi.size(),
                riutilizzati, daGenerare.size(), obsoleti.size());
        try {
            indicizzatoreDocumenti.indicizzaDocumenti(List.of(documento));
            for (int i = 0; i < nuovi.size(); i += BATCH_CHUNKS) {
                indicizzatoreChunks.indicizzaChunks(
                        nuovi.subList(i, Math.min(i + BATCH_CHUNKS, nuovi.size())));
            }
            eliminaChunks(obsoleti);
            refreshIndici();
            verificaIndicizzazione(idDocumento, nuovi.size());
        } finally {
            cache.invalidaTutto();
        }
        log.info("AI UPSERT COMPLETATO | documento [{}] | tempo [{} ms]",
                idDocumento, System.currentTimeMillis() - start);
    }

    public synchronized void cancella(String tipoContenuto, Integer idContenuto) throws Exception {
        long start = System.currentTimeMillis();
        validaIdentificativo(tipoContenuto, idContenuto);
        String idDocumento = tipoContenuto + ":" + idContenuto;
        client.indices().refresh(r -> r.index(IndexManagerAI.INDICE_CHUNKS));
        List<String> ids = caricaChunks(idDocumento).stream()
                .map(DocumentoChunk::getId)
                .toList();
        try {
            eliminaChunks(ids);
            client.delete(d -> d
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .id(idDocumento));
            refreshIndici();
            if (client.exists(e -> e
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .id(idDocumento)).value()) {
                throw new IllegalStateException(
                        "Documento ancora presente: " + idDocumento);
            }
            if (contaChunks(idDocumento) != 0) {
                throw new IllegalStateException(
                        "Chunk residui: " + idDocumento);
            }
        } finally {
            cache.invalidaTutto();
        }
        log.info("AI DELETE COMPLETATO | documento [{}] | chunk eliminati [{}] | tempo [{} ms]",
                idDocumento, ids.size(), System.currentTimeMillis() - start);
    }

    private List<DocumentoChunk> caricaChunks(String idDocumento) throws IOException {
        SearchResponse<DocumentoChunk> response = client.search(s -> s
                .index(IndexManagerAI.INDICE_CHUNKS)
                .size(MAX_CHUNKS_DOCUMENTO)
                .trackTotalHits(t -> t.enabled(true))
                .query(q -> q.term(t -> t
                        .field("idDocumento")
                        .value(idDocumento))),
                DocumentoChunk.class);
        if (response.timedOut() || response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Ricerca chunk incompleta: " + idDocumento);
        }
        if (response.hits().total() == null
                || response.hits().total().value() != response.hits().hits().size()) {
            throw new IllegalStateException("Chunk non recuperati integralmente: " + idDocumento);
        }
        List<DocumentoChunk> chunks = new ArrayList<>();
        for (Hit<DocumentoChunk> hit : response.hits().hits()) {
            DocumentoChunk chunk = hit.source();
            if (chunk == null
                    || !idDocumento.equals(chunk.getIdDocumento())
                    || !hit.id().equals(chunk.getId())) {
                throw new IllegalStateException("Chunk Elasticsearch non valido: " + hit.id());
            }
            chunks.add(chunk);
        }
        return chunks;
    }

    private void generaEmbedding(List<DocumentoChunk> chunks) throws Exception {
        for (int i = 0; i < chunks.size(); i += GeneratoreEmbeddingAI.BATCH_SIZE) {
            generatore.generaEmbedding(chunks.subList(i,
                    Math.min(i + GeneratoreEmbeddingAI.BATCH_SIZE, chunks.size())));
        }
    }

    private boolean vettoreValido(List<Double> vettore) {
        if (vettore == null
                || vettore.size() != ConfigurazioneChunking.DIMENSIONI_EMBEDDING) {
            return false;
        }
        double norma = 0;
        for (Double valore : vettore) {
            if (valore == null || !Double.isFinite(valore)) {
                return false;
            }
            norma += valore * valore;
        }
        return Double.isFinite(norma) && norma > 0;
    }

    private void eliminaChunks(List<String> ids) throws IOException {
        for (int i = 0; i < ids.size(); i += BATCH_CHUNKS) {
            BulkRequest.Builder bulk = new BulkRequest.Builder();
            for (String id : ids.subList(i, Math.min(i + BATCH_CHUNKS, ids.size()))) {
                bulk.operations(op -> op.delete(d -> d
                        .index(IndexManagerAI.INDICE_CHUNKS)
                        .id(id)));
            }
            BulkResponse response = client.bulk(bulk.build());
            if (response.errors()) {
                response.items().forEach(item -> {
                    if (item.error() != null) {
                        log.error("ERRORE DELETE CHUNK [{}]: {}",
                                item.id(), item.error().reason());
                    }
                });
                throw new IOException("Errore cancellazione bulk chunk");
            }
        }
    }

    private void arricchisciMetadati(DocumentoAI d) {
        if (!TIPI_GIURIDICI.contains(d.getTipoContenuto())) {
            return;
        }
        MetadatiGiuridiciAI m = mapper.loadMetadatiGiuridiciDocumentoAI(
                d.getIdContenuto(), d.getTipoContenuto());
        if (m == null) {
            throw new IllegalStateException(
                    "Metadati giuridici non disponibili: " + d.getIdDocumento());
        }
        if (!Objects.equals(d.getIdDocumento(), m.idDocumento())) {
            throw new IllegalStateException("Identificativo metadati non coerente");
        }
        if (!Objects.equals(d.getData(), m.dataAtto())) {
            throw new IllegalStateException(
                    "Data documento differente dalla data archivio: " + d.getIdDocumento());
        }
        d.setIdNaturaAtto(m.idNaturaAtto());
        d.setNaturaAtto(m.naturaAtto());
        d.setNumeroAtto(m.numeroAtto());
        d.setNumeroAttoNormalizzato(
                NormalizzatoreRiferimentiAI.normalizzaNumeroAtto(m.numeroAtto()));
        d.setAliasNumeroAtto(
                NormalizzatoreRiferimentiAI.generaAliasNumeroAtto(
                        m.numeroAtto(), m.annoAtto(), m.tipoContenuto()));
        d.setAnnoAtto(m.annoAtto());
        d.setIdOrgano(m.idOrgano());
        d.setOrgano(m.organo());
        d.setIdRegione(m.idRegione());
        d.setProtocollo(m.protocollo());
        d.setProtocolloNormalizzato(
                NormalizzatoreRiferimentiAI.normalizzaProtocollo(m.protocollo()));
        d.setNumeroGU(m.numeroGU());
        d.setDataGU(m.dataGU());
        if (d.getDataGU() != null) {
            LocalDate.parse(d.getDataGU());
        }
    }

    private void validaDocumento(DocumentoAI d) {
        Objects.requireNonNull(d, "Documento mancante");
        validaIdentificativo(d.getTipoContenuto(), d.getIdContenuto());
        String idAtteso = d.getTipoContenuto() + ":" + d.getIdContenuto();
        if (!idAtteso.equals(d.getIdDocumento())) {
            throw new IllegalArgumentException("Identificativo documento non coerente");
        }
        if (d.getTitolo() == null || d.getTitolo().isBlank()) {
            throw new IllegalArgumentException("Titolo documento mancante");
        }
        if (d.getClassificazioni() == null || d.getClassificazioni().isEmpty()) {
            throw new IllegalArgumentException("Documento senza classificazioni: " + idAtteso);
        }
        if (!Integer.valueOf(1).equals(d.getVersioneFormato())) {
            throw new IllegalArgumentException("Versione documento non supportata");
        }
        if (d.getData() != null) {
            LocalDate.parse(d.getData());
        }
    }

    private void validaIdentificativo(String tipoContenuto, Integer idContenuto) {
        if (tipoContenuto == null || !TIPI_CONTENUTO.contains(tipoContenuto)
                || idContenuto == null || idContenuto <= 0) {
            throw new IllegalArgumentException("Identificativo contenuto non valido");
        }
    }

    private void refreshIndici() throws IOException {
        client.indices().refresh(r -> r.index(List.of(
                IndexManagerAI.INDICE_DOCUMENTI,
                IndexManagerAI.INDICE_CHUNKS)));
    }

    private long contaChunks(String idDocumento) throws IOException {
        var response = client.count(c -> c
                .index(IndexManagerAI.INDICE_CHUNKS)
                .query(q -> q.term(t -> t
                        .field("idDocumento")
                        .value(idDocumento))));
        if (response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Conteggio chunk incompleto");
        }
        return response.count();
    }

    private void verificaIndicizzazione(String idDocumento, int numeroChunk) throws IOException {
        if (!client.exists(e -> e
                .index(IndexManagerAI.INDICE_DOCUMENTI)
                .id(idDocumento)).value()) {
            throw new IllegalStateException("Documento non indicizzato: " + idDocumento);
        }
        long presenti = contaChunks(idDocumento);
        if (presenti != numeroChunk) {
            throw new IllegalStateException("Numero chunk non coerente: "
                    + idDocumento + " attesi=" + numeroChunk + " presenti=" + presenti);
        }
    }
}
