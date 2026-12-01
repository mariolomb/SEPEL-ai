package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.BulkResponse;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.bulk.BulkResponseItem;
import co.elastic.clients.elasticsearch.core.search.Hit;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.MetadatiGiuridiciAI;
import it.sepel.ai.search.NormalizzatoreRiferimentiAI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ArricchitoreMetadatiAI {

    private static final Logger log = LoggerFactory.getLogger(ArricchitoreMetadatiAI.class);
    private static final int BATCH_SIZE = 200;
    private final ElasticsearchClient client;

    public ArricchitoreMetadatiAI(ElasticsearchClient client) {
        this.client = Objects.requireNonNull(client);
    }

    public void simula(List<MetadatiGiuridiciAI> metadati) throws Exception {
        esegui(metadati, true);
    }

    public void arricchisci(List<MetadatiGiuridiciAI> metadati) throws Exception {
        esegui(metadati, false);
    }

    private void esegui(List<MetadatiGiuridiciAI> metadati, boolean simulazione) throws Exception {
        long start = System.currentTimeMillis();
        Map<String, DocumentoAI> documenti = caricaDocumentiElastic();
        Set<String> identificativi = new HashSet<>();
        Map<String, Map<String, Object>> aggiornamenti = new LinkedHashMap<>();
        int assenti = 0;
        int dateDifferenti = 0;
        int senzaNumero = 0;
        int senzaProtocollo = 0;
        int conAliasMultipli = 0;
        for (MetadatiGiuridiciAI m : metadati) {
            if (m.idDocumento() == null || !identificativi.add(m.idDocumento())) {
                throw new IllegalStateException("Identificativo metadati non valido o duplicato: " + m.idDocumento());
            }
            DocumentoAI documento = documenti.get(m.idDocumento());
            if (documento == null) {
                assenti++;
                continue;
            }
            if (!Objects.equals(documento.getData(), m.dataAtto())) {
                dateDifferenti++;
                log.warn("DATA DIFFERENTE [{}] | Elasticsearch [{}] | MySQL [{}]",
                        m.idDocumento(), documento.getData(), m.dataAtto());
            }
            Map<String, Object> campi = preparaCampi(m);
            if (campi.get("numeroAttoNormalizzato") == null) {
                senzaNumero++;
            }
            if (campi.get("protocolloNormalizzato") == null) {
                senzaProtocollo++;
            }
            if (NormalizzatoreRiferimentiAI.generaAliasNumeroAtto(
                    m.numeroAtto(), m.annoAtto(), m.tipoContenuto()).size() > 1) {
                conAliasMultipli++;
            }
            aggiornamenti.put(m.idDocumento(), campi);
        }
        Set<String> senzaMetadati = new HashSet<>(documenti.keySet());
        senzaMetadati.removeAll(aggiornamenti.keySet());
        log.info("========== ARRICCHIMENTO METADATI ==========");
        log.info("MODALITA: {}", simulazione ? "SIMULAZIONE" : "SCRITTURA");
        log.info("METADATI MYSQL: {}", metadati.size());
        log.info("DOCUMENTI ELASTICSEARCH: {}", documenti.size());
        log.info("AGGIORNAMENTI PREPARATI: {}", aggiornamenti.size());
        log.info("DOCUMENTI ASSENTI IN ELASTICSEARCH: {}", assenti);
        log.info("DOCUMENTI SENZA METADATI MYSQL: {}", senzaMetadati.size());
        log.info("DATE DIFFERENTI: {}", dateDifferenti);
        log.info("SENZA NUMERO: {}", senzaNumero);
        log.info("SENZA PROTOCOLLO: {}", senzaProtocollo);
        log.info("CON ALIAS MULTIPLI: {}", conAliasMultipli);
        if (!senzaMetadati.isEmpty()) {
            throw new IllegalStateException("Documenti senza metadati: " + senzaMetadati);
        }
        if (dateDifferenti > 0) {
            throw new IllegalStateException("Rilevate date differenti tra MySQL ed Elasticsearch");
        }
        stampaCampione(aggiornamenti);
        if (!simulazione) {
            aggiornaDocumenti(aggiornamenti);
        }
        log.info("TEMPO COMPLESSIVO: {} ms", System.currentTimeMillis() - start);
    }

    private Map<String, DocumentoAI> caricaDocumentiElastic() throws Exception {
        Map<String, DocumentoAI> documenti = new HashMap<>();
        for (String tipo : List.of("NORMATIVA", "GIURISPRUDENZA", "PRASSI")) {
            SearchResponse<DocumentoAI> response = client.search(s -> s
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .size(10000)
                    .trackTotalHits(t -> t.enabled(true))
                    .query(q -> q.term(t -> t
                            .field("tipoContenuto")
                            .value(tipo)))
                    .source(src -> src.filter(f -> f.includes(
                            "idDocumento", "tipoContenuto", "data"))),
                    DocumentoAI.class);
            if (response.timedOut() || response.shards().failed().intValue() > 0) {
                throw new IllegalStateException("Ricerca incompleta: " + tipo);
            }
            if (response.hits().total() == null
                    || response.hits().total().value() != response.hits().hits().size()) {
                throw new IllegalStateException("Documenti non recuperati integralmente: " + tipo);
            }
            for (Hit<DocumentoAI> hit : response.hits().hits()) {
                DocumentoAI documento = hit.source();
                if (documento == null || !hit.id().equals(documento.getIdDocumento())) {
                    throw new IllegalStateException("Documento Elasticsearch non valido");
                }
                if (documenti.put(documento.getIdDocumento(), documento) != null) {
                    throw new IllegalStateException("Documento duplicato: " + documento.getIdDocumento());
                }
            }
        }
        return documenti;
    }

    private Map<String, Object> preparaCampi(MetadatiGiuridiciAI m) {
        Map<String, Object> campi = new LinkedHashMap<>();
        campi.put("idNaturaAtto", m.idNaturaAtto());
        campi.put("naturaAtto", m.naturaAtto());
        campi.put("numeroAtto", m.numeroAtto());
        campi.put("numeroAttoNormalizzato",
                NormalizzatoreRiferimentiAI.normalizzaNumeroAtto(m.numeroAtto()));
        campi.put("aliasNumeroAtto",
                NormalizzatoreRiferimentiAI.generaAliasNumeroAtto(
                        m.numeroAtto(), m.annoAtto(), m.tipoContenuto()));
        campi.put("annoAtto", m.annoAtto());
        campi.put("idOrgano", m.idOrgano());
        campi.put("organo", m.organo());
        campi.put("idRegione", m.idRegione());
        campi.put("protocollo", m.protocollo());
        campi.put("protocolloNormalizzato",
                NormalizzatoreRiferimentiAI.normalizzaProtocollo(m.protocollo()));
        campi.put("numeroGU", m.numeroGU());
        campi.put("dataGU", m.dataGU());
        if (m.dataGU() != null) {
            LocalDate.parse(m.dataGU());
        }
        return campi;
    }

    private void aggiornaDocumenti(Map<String, Map<String, Object>> aggiornamenti) throws Exception {
        List<Map.Entry<String, Map<String, Object>>> batch = new ArrayList<>();
        int aggiornati = 0;
        for (Map.Entry<String, Map<String, Object>> entry : aggiornamenti.entrySet()) {
            batch.add(entry);
            if (batch.size() >= BATCH_SIZE) {
                inviaBatch(batch);
                aggiornati += batch.size();
                batch.clear();
                log.info("DOCUMENTI ELABORATI: {} / {}", aggiornati, aggiornamenti.size());
            }
        }
        if (!batch.isEmpty()) {
            inviaBatch(batch);
            aggiornati += batch.size();
        }
        client.indices().refresh(r -> r.index(IndexManagerAI.INDICE_DOCUMENTI));
        log.info("DOCUMENTI ELABORATI TOTALI: {}", aggiornati);
    }

    private void inviaBatch(List<Map.Entry<String, Map<String, Object>>> batch) throws Exception {
        BulkRequest.Builder bulk = new BulkRequest.Builder();
        for (Map.Entry<String, Map<String, Object>> entry : batch) {
            bulk.operations(op -> op.update(u -> u
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .id(entry.getKey())
                    .action(a -> a
                            .doc(entry.getValue())
                            .docAsUpsert(false))));
        }
        BulkResponse response = client.bulk(bulk.build());
        if (response.errors()) {
            for (BulkResponseItem item : response.items()) {
                if (item.error() != null) {
                    log.error("ERRORE AGGIORNAMENTO [{}]: {}",
                            item.id(), item.error().reason());
                }
            }
            throw new IllegalStateException("Errore durante il Bulk Update");
        }
    }

    private void stampaCampione(Map<String, Map<String, Object>> aggiornamenti) {
        for (String id : List.of(
                "NORMATIVA:101965",
                "NORMATIVA:102274",
                "GIURISPRUDENZA:125599",
                "GIURISPRUDENZA:124311",
                "PRASSI:125604",
                "PRASSI:98279")) {
            log.info("CAMPIONE [{}]: {}", id, aggiornamenti.get(id));
        }
    }
}
