package it.sepel.ai.search;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.JsonData;
import it.sepel.ai.indexing.ConfigurazioneChunking;
import it.sepel.ai.indexing.IndexManagerAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public class MotoreRicercaAI {
    private static final Logger log = LoggerFactory.getLogger(MotoreRicercaAI.class);
    private final ElasticsearchClient client;
    private static final String SCRIPT_TEMPORALE = """
    double temporale = params.fattoreDataAssente;
    if (doc['data'].size() != 0) {
        double giorni = Math.max(0.0, (params.now - doc['data'].value.toInstant().toEpochMilli()) / 86400000.0);
        double distanza = Math.max(0.0, giorni - params.offsetGiorni);
        temporale = Math.exp(-Math.log(2.0) * Math.pow(distanza / params.scalaGiorni, 2.0));
    }
    double fattore = 1.0 - params.pesoTemporale + params.pesoTemporale * temporale;
    """;
    private static final String SCRIPT_SCORE = """
    double semantica = (cosineSimilarity(params.queryVector, 'embedding') + 1.0) / 2.0;
    """ + SCRIPT_TEMPORALE + """
    return semantica * fattore;
    """;
    private static final String SCRIPT_SCORE_PORTALE = """
    double coseno = cosineSimilarity(params.queryVector, 'embedding');
    if (coseno < params.similaritaMinima) {
        return 0.0;
    }
    double semantica = (coseno + 1.0) / 2.0;
    """ + SCRIPT_TEMPORALE + """
    return semantica * fattore;
    """;
    private static final String SCRIPT_BM25 = SCRIPT_TEMPORALE + """
    return _score * fattore;
    """;
    public MotoreRicercaAI(ElasticsearchClient client) {
        this.client = client;
    }
    public List<RisultatoRicercaAI> ricercaVettoriale(
            List<Float> embedding,
            ConfigurazioneRicercaTipo configurazione,
            List<Integer> idMaterie,
            List<Integer> idArgomenti,
            List<ClassificazioneDomandaAI> classificazioni) throws Exception {
        if (embedding == null || embedding.size() != ConfigurazioneChunking.DIMENSIONI_EMBEDDING) {
            throw new IllegalArgumentException("Embedding della domanda non valido");
        }
        List<Query> filtri = new ArrayList<>();
        filtri.add(Query.of(q -> q.term(t -> t
                .field("tipoContenuto")
                .value(configurazione.tipoContenuto()))));
        filtri.add(Query.of(q -> q.exists(e -> e.field("embedding"))));
        filtri.add(Query.of(q -> q.term(t -> t
                .field("modelloEmbedding")
                .value(ConfigurazioneChunking.MODELLO_EMBEDDING))));
        aggiungiFiltro(filtri, "idMaterie", idMaterie);
        aggiungiFiltro(filtri, "idArgomenti", idArgomenti);
        Query queryBase = Query.of(q -> q.scriptScore(ss -> ss
                .query(f -> f.bool(b -> b.filter(filtri)))
                .script(sc -> sc.inline(i -> i
                        .source(configurazione.similaritaMinima() == null
                                ? SCRIPT_SCORE : SCRIPT_SCORE_PORTALE)
                        .params(configurazione.similaritaMinima() == null
                                ? Map.of() : Map.of("similaritaMinima",
                                        JsonData.of(configurazione.similaritaMinima())))
                        .params("queryVector", JsonData.of(embedding))
                        .params("now", JsonData.of(System.currentTimeMillis()))
                        .params("pesoTemporale", JsonData.of(configurazione.pesoTemporale()))
                        .params("offsetGiorni", JsonData.of(configurazione.offsetAnni() * 365.25))
                        .params("fattoreDataAssente", JsonData.of(ConfigurazioneRicercaAI.FATTORE_DATA_ASSENTE))
                        .params("scalaGiorni", JsonData.of(configurazione.scalaAnni() * 365.25))))));
        Query queryFinale = BoostClassificazioneAI.applica(queryBase, classificazioni);
        SearchResponse<DocumentoChunk> response = client.search(s -> s
                .index(IndexManagerAI.INDICE_CHUNKS)
                .size(configurazione.maxRisultati())
                .minScore(configurazione.similaritaMinima() == null ? null : 0.000000001)
                .query(queryFinale)
                .collapse(c -> c.field("idDocumento"))
                .source(src -> src.filter(f -> f.includes(
                        "id",
                        "idDocumento",
                        "idContenuto",
                        "titolo",
                        "tipoContenuto",
                        "data",
                        "numeroChunk",
                        "totaleChunk",
                        "idParte",
                        "numeroParte",
                        "titoloParte",
                        "tipoParte",
                        "offsetInizio",
                        "offsetFine",
                        "testoChunk",
                        "numeroToken",
                        "classificazioni",
                        "idMaterie",
                        "idArgomenti",
                        "idOggetti"))),
                DocumentoChunk.class);
        if (response.timedOut() || response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Ricerca Elasticsearch incompleta");
        }
        List<RisultatoRicercaAI> risultati = new ArrayList<>();
        int posizione = 1;
        for (Hit<DocumentoChunk> hit : response.hits().hits()) {
            if (hit.source() != null && hit.score() != null) {
                risultati.add(new RisultatoRicercaAI(
                        hit.source(),
                        hit.score(),
                        posizione++,
                        "VETTORIALE_" + configurazione.tipoContenuto()));
            }
        }
        log.info("RICERCA [{}] | risultati [{}] | tempo ES [{} ms]",
                configurazione.tipoContenuto(), risultati.size(), response.took());
        return risultati;
    }
    private void aggiungiFiltro(List<Query> filtri, String campo, List<Integer> valori) {
        if (valori == null || valori.isEmpty()) {
            return;
        }
        List<FieldValue> fieldValues = valori.stream()
                .map(v -> FieldValue.of(v.longValue()))
                .toList();
        filtri.add(Query.of(q -> q.terms(t -> t
                .field(campo)
                .terms(v -> v.value(fieldValues)))));
    }
    public Map<String, List<RisultatoRicercaAI>> ricercaTutteTipologie(
            List<Float> embedding,
            List<Integer> idMaterie,
            List<Integer> idArgomenti) throws Exception {
        Map<String, List<RisultatoRicercaAI>> risultati = new LinkedHashMap<>();
        for (ConfigurazioneRicercaTipo configurazione : ConfigurazioneRicercaAI.TIPOLOGIE) {
            risultati.put(configurazione.tipoContenuto(),
                    ricercaVettoriale(embedding, configurazione, idMaterie, idArgomenti));
        }
        return risultati;
    }
    public List<RisultatoRicercaAI> ricercaTestuale(
            String domanda,
            ConfigurazioneRicercaTipo configurazione,
            List<Integer> idMaterie,
            List<Integer> idArgomenti,
            List<ClassificazioneDomandaAI> classificazioni) throws Exception {
        if (domanda == null || domanda.isBlank()) {
            throw new IllegalArgumentException("Domanda non valida");
        }
        List<Query> filtri = new ArrayList<>();
        filtri.add(Query.of(q -> q.term(t -> t
                .field("tipoContenuto")
                .value(configurazione.tipoContenuto()))));
        aggiungiFiltro(filtri, "idMaterie", idMaterie);
        aggiungiFiltro(filtri, "idArgomenti", idArgomenti);
        Query queryTestuale = Query.of(q -> q.bool(b -> b
                .filter(filtri)
                .should(sh -> sh.multiMatch(m -> m
                        .query(domanda)
                        .fields("titolo^2", "titoloParte^2", "testoChunk")
                        .minimumShouldMatch(configurazione.corrispondenzaTestuale())))
                .should(sh -> sh.matchPhrase(m -> m
                        .field("titolo")
                        .query(domanda)
                        .slop(5)
                        .boost(2.0f)))
                .should(sh -> sh.matchPhrase(m -> m
                        .field("testoChunk")
                        .query(domanda)
                        .slop(5)
                        .boost(2.0f)))
                .minimumShouldMatch("1")));
        Query queryBase = Query.of(q -> q.scriptScore(ss -> ss
                .query(queryTestuale)
                .script(sc -> sc.inline(i -> i
                        .source(SCRIPT_BM25)
                        .params("now", JsonData.of(System.currentTimeMillis()))
                        .params("pesoTemporale", JsonData.of(configurazione.pesoTemporale()))
                        .params("offsetGiorni", JsonData.of(configurazione.offsetAnni() * 365.25))
                        .params("scalaGiorni", JsonData.of(configurazione.scalaAnni() * 365.25))
                        .params("fattoreDataAssente", JsonData.of(ConfigurazioneRicercaAI.FATTORE_DATA_ASSENTE))))));
        Query queryFinale = BoostClassificazioneAI.applica(queryBase, classificazioni);
        SearchResponse<DocumentoChunk> response = client.search(s -> s
                .index(IndexManagerAI.INDICE_CHUNKS)
                .size(configurazione.maxRisultati())
                .query(queryFinale)
                .collapse(c -> c.field("idDocumento"))
                .source(src -> src.filter(f -> f.includes(
                        "id",
                        "idDocumento",
                        "idContenuto",
                        "titolo",
                        "tipoContenuto",
                        "data",
                        "numeroChunk",
                        "totaleChunk",
                        "titoloParte",
                        "testoChunk",
                        "numeroToken",
                        "classificazioni",
                        "idMaterie",
                        "idArgomenti",
                        "idOggetti"))),
                DocumentoChunk.class);
        if (response.timedOut() || response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Ricerca BM25 incompleta");
        }
        List<RisultatoRicercaAI> risultati = new ArrayList<>();
        int posizione = 1;
        for (Hit<DocumentoChunk> hit : response.hits().hits()) {
            if (hit.source() != null && hit.score() != null) {
                risultati.add(new RisultatoRicercaAI(
                        hit.source(),
                        hit.score(),
                        posizione++,
                        "BM25_" + configurazione.tipoContenuto()));
            }
        }
        log.info("RICERCA BM25 [{}] | risultati [{}] | tempo ES [{} ms]",
                configurazione.tipoContenuto(), risultati.size(), response.took());
        return risultati;
    }
    public List<RisultatoRicercaAI> ricercaIbrida(
            String domanda,
            List<Float> embedding,
            ConfigurazioneRicercaTipo configurazione,
            List<Integer> idMaterie,
            List<Integer> idArgomenti,
            List<ClassificazioneDomandaAI> classificazioni) throws Exception {
        int numeroCandidati = configurazione.maxRisultati()
                * ConfigurazioneRicercaAI.MOLTIPLICATORE_CANDIDATI;
        ConfigurazioneRicercaTipo estesa = configurazione.conMaxRisultati(numeroCandidati);
        List<RisultatoRicercaAI> vettoriali = ricercaVettoriale(
                embedding, estesa, idMaterie, idArgomenti, classificazioni);
        List<RisultatoRicercaAI> testuali = ricercaTestuale(
                domanda, estesa, idMaterie, idArgomenti, classificazioni);
        FusioneRrfAI fusione = new FusioneRrfAI();
        List<RisultatoRicercaAI> risultati = fusione.fondi(
                vettoriali, testuali, configurazione);
        log.info("RICERCA IBRIDA [{}] | vettoriali [{}] | BM25 [{}] | risultati [{}]",
                configurazione.tipoContenuto(), vettoriali.size(),
                testuali.size(), risultati.size());
        return risultati;
    }
    public Map<String, List<RisultatoRicercaAI>> ricercaIbridaTutteTipologie(
            String domanda,
            List<Float> embedding,
            List<Integer> idMaterie,
            List<Integer> idArgomenti,
            List<ClassificazioneDomandaAI> classificazioni) throws Exception {
        Map<String, List<RisultatoRicercaAI>> risultati = new LinkedHashMap<>();
        for (ConfigurazioneRicercaTipo configurazione : ConfigurazioneRicercaAI.TIPOLOGIE) {
            risultati.put(configurazione.tipoContenuto(),
                    ricercaIbrida(domanda, embedding, configurazione,
                            idMaterie, idArgomenti, classificazioni));
        }
        return risultati;
    }
    public Map<String, List<RisultatoRicercaAI>> ricercaIbridaTutteTipologie(
            String domanda,
            List<Float> embedding,
            List<Integer> idMaterie,
            List<Integer> idArgomenti) throws Exception {
        return ricercaIbridaTutteTipologie(domanda, embedding,
                idMaterie, idArgomenti, List.of());
    }
    public List<RisultatoRicercaAI> ricercaVettoriale(
            List<Float> embedding,
            ConfigurazioneRicercaTipo configurazione,
            List<Integer> idMaterie,
            List<Integer> idArgomenti) throws Exception {
        return ricercaVettoriale(embedding, configurazione,
                idMaterie, idArgomenti, List.of());
    }
    public List<RisultatoRicercaAI> ricercaTestuale(
            String domanda,
            ConfigurazioneRicercaTipo configurazione,
            List<Integer> idMaterie,
            List<Integer> idArgomenti) throws Exception {
        return ricercaTestuale(domanda, configurazione,
                idMaterie, idArgomenti, List.of());
    }
    public List<RisultatoRicercaAI> ricercaIbrida(
            String domanda,
            List<Float> embedding,
            ConfigurazioneRicercaTipo configurazione,
            List<Integer> idMaterie,
            List<Integer> idArgomenti) throws Exception {
        return ricercaIbrida(domanda, embedding, configurazione,
                idMaterie, idArgomenti, List.of());
    }
}
