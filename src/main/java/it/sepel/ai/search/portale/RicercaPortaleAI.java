package it.sepel.ai.search.portale;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.search.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public class RicercaPortaleAI {
    private static final Logger log = LoggerFactory.getLogger(RicercaPortaleAI.class);
    private static final int MAX_RISULTATI_PER_TIPO = 300;
    private final GeneratoreEmbeddingDomandaAI generatoreEmbedding;
    private final MotoreRicercaAI motoreRicerca;
    private final CaricatoreMetadatiAI caricatoreMetadati;
    private final CacheRicercaPortaleAI cache;
    public RicercaPortaleAI(
            GeneratoreEmbeddingDomandaAI generatoreEmbedding,
            MotoreRicercaAI motoreRicerca,
            CaricatoreMetadatiAI caricatoreMetadati,
            CacheRicercaPortaleAI cache) {
        this.generatoreEmbedding = generatoreEmbedding;
        this.motoreRicerca = motoreRicerca;
        this.caricatoreMetadati = caricatoreMetadati;
        this.cache = cache;
    }
    public RisultatoRicercaPortaleAI cerca(RichiestaRicercaPortaleAI richiesta) throws Exception {
        return cerca(richiesta, "TEST_LOCALE");
    }
    public RisultatoRicercaPortaleAI cerca(
            RichiestaRicercaPortaleAI richiesta,
            String ambitoAccesso) throws Exception {
        long inizio = System.currentTimeMillis();
        validaRichiesta(richiesta);
        if (ambitoAccesso == null || ambitoAccesso.isBlank()) {
            throw new IllegalArgumentException("Ambito di accesso mancante");
        }
        String term = richiesta.term().strip();
        String queryType = normalizza(richiesta.queryType(), "TEXT");
        String tipoContenuto = normalizza(richiesta.tipoContenuto(), "QUESITO");
        String ordinamento = normalizza(richiesta.ordinamento(), "SCORE");
        CacheRicercaPortaleAI.Chiave chiave
                = new CacheRicercaPortaleAI.Chiave(term, queryType, ambitoAccesso);
        CacheRicercaPortaleAI.Ricerca ricerca = cache.get(chiave).orElse(null);
        boolean cacheHit = ricerca != null;
        if (!cacheHit) {
            ricerca = eseguiRicerca(term, queryType);
            cache.put(chiave, ricerca);
        }
        List<CacheRicercaPortaleAI.Documento> selezionati
                = new ArrayList<>(ricerca.risultati()
                        .getOrDefault(tipoContenuto, List.of()));
        if ("DATA".equals(ordinamento)) {
            selezionati.sort(Comparator.comparing(
                    CacheRicercaPortaleAI.Documento::data,
                    Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(CacheRicercaPortaleAI.Documento::idDocumento));
        }
        int totale = selezionati.size();
        int count = richiesta.count();
        int totalPagesCount = (totale + count - 1) / count;
        int pageIdx = Math.min(richiesta.pageIdx(),
                Math.max(0, totalPagesCount - 1));
        int from = Math.min(pageIdx * count, totale);
        int to = Math.min(from + count, totale);
        List<CacheRicercaPortaleAI.Documento> pagina
                = selezionati.subList(from, to);
        List<DocumentoRicercaPortaleAI> records = caricaPagina(pagina);
        long tempo = System.currentTimeMillis() - inizio;
        log.info("RICERCA PORTALE | TIPO [{}] | CATEGORIA [{}] | PAGINA [{}] | CACHE [{}] | TEMPO [{} ms] | CACHE SIZE [{}]",
                queryType, tipoContenuto, pageIdx,
                cacheHit ? "HIT" : "MISS", tempo, cache.size());
        return new RisultatoRicercaPortaleAI(
                term, queryType, tipoContenuto, ordinamento,
                pageIdx, totalPagesCount, totale,
                ricerca.conteggi(), List.copyOf(records),
                ricerca.risultatiLimitati(), tempo);
    }
    private CacheRicercaPortaleAI.Ricerca eseguiRicerca(
            String term, String queryType) throws Exception {
        List<Float> embedding = "TEXT".equals(queryType)
                ? List.of() : generatoreEmbedding.genera(term);
        Map<String, List<CacheRicercaPortaleAI.Documento>> risultati
                = new LinkedHashMap<>();
        Map<String, Long> conteggi = new LinkedHashMap<>();
        boolean risultatiLimitati = false;
        for (ConfigurazioneRicercaTipo base : ConfigurazioneRicercaAI.TIPOLOGIE) {
            ConfigurazioneRicercaTipo configurazione
                    = base.conMaxRisultati(MAX_RISULTATI_PER_TIPO)
                            .conCriteriPortale(sogliaSemantica(base.tipoContenuto()));
            List<RisultatoRicercaAI> rr = switch (queryType) {
                case "TEXT" ->
                    motoreRicerca.ricercaTestuale(
                    term, configurazione,
                    List.of(), List.of(), List.of());
                case "SEMANTIC" ->
                    motoreRicerca.ricercaVettoriale(
                    embedding, configurazione,
                    List.of(), List.of(), List.of());
                case "HYBRID" ->
                    motoreRicerca.ricercaIbrida(
                    term, embedding, configurazione,
                    List.of(), List.of(), List.of());
                default ->
                    throw new IllegalArgumentException(
                            "Tipo ricerca non valido");
            };
            List<CacheRicercaPortaleAI.Documento> documenti = rr.stream()
                    .map(r -> new CacheRicercaPortaleAI.Documento(
                            r.chunk().getIdDocumento(),
                            r.chunk().getData(),
                            r.score()))
                    .sorted(Comparator.comparingDouble(
                            CacheRicercaPortaleAI.Documento::score)
                            .reversed()
                            .thenComparing(CacheRicercaPortaleAI.Documento::idDocumento))
                    .toList();
            risultati.put(base.tipoContenuto(), documenti);
            conteggi.put(base.tipoContenuto(), (long) documenti.size());
            if (documenti.size() >= MAX_RISULTATI_PER_TIPO) {
                risultatiLimitati = true;
            }
        }
        return new CacheRicercaPortaleAI.Ricerca(
                Map.copyOf(risultati),
                Map.copyOf(conteggi),
                risultatiLimitati);
    }
    private double sogliaSemantica(String tipoContenuto) {
        return switch (tipoContenuto) {
            case "NORMATIVA", "PRASSI", "CORSO", "MODULO_GEMO" -> 0.50;
            case "GIURISPRUDENZA", "ARTICOLO_RIVISTA", "ARTICOLO_FOCUS" -> 0.55;
            case "QUESITO" -> 0.60;
            default -> throw new IllegalArgumentException("Tipo contenuto non valido");
        };
    }
    private List<DocumentoRicercaPortaleAI> caricaPagina(
            List<CacheRicercaPortaleAI.Documento> pagina) throws Exception {
        if (pagina.isEmpty()) {
            return List.of();
        }
        List<String> ids = pagina.stream()
                .map(CacheRicercaPortaleAI.Documento::idDocumento)
                .toList();
        Map<String, DocumentoAI> metadati = caricatoreMetadati.carica(ids);
        List<DocumentoRicercaPortaleAI> records = new ArrayList<>();
        for (CacheRicercaPortaleAI.Documento r : pagina) {
            DocumentoAI d = metadati.get(r.idDocumento());
            if (d == null) {
                cache.invalidaTutto();
                throw new IllegalStateException(
                        "Metadati mancanti: " + r.idDocumento());
            }
            records.add(new DocumentoRicercaPortaleAI(
                    d.getIdDocumento(),
                    d.getIdContenuto(),
                    d.getTipoContenuto(),
                    d.getTitolo(),
                    d.getSottotitolo(),
                    d.getAutore(),
                    d.getData(),
                    null,
                    r.score()));
        }
        return records;
    }
    private String normalizza(String valore, String defaultValue) {
        return valore == null || valore.isBlank()
                ? defaultValue
                : valore.strip().toUpperCase(Locale.ROOT);
    }
    private void validaRichiesta(RichiestaRicercaPortaleAI r) {
        if (r == null || r.term() == null || r.term().isBlank()) {
            throw new IllegalArgumentException("Termine di ricerca mancante");
        }
        if (r.term().length() > 4000) {
            throw new IllegalArgumentException("Termine di ricerca troppo lungo");
        }
        if (r.count() < 1 || r.count() > 100 || r.pageIdx() < 0) {
            throw new IllegalArgumentException("Paginazione non valida");
        }
        if (!List.of("TEXT", "SEMANTIC", "HYBRID")
                .contains(normalizza(r.queryType(), "TEXT"))) {
            throw new IllegalArgumentException("Tipo ricerca non valido");
        }
        if (!List.of("DATA", "SCORE")
                .contains(normalizza(r.ordinamento(), "SCORE"))) {
            throw new IllegalArgumentException("Ordinamento non valido");
        }
        String tipo = normalizza(r.tipoContenuto(), "QUESITO");
        if (ConfigurazioneRicercaAI.TIPOLOGIE.stream()
                .noneMatch(c -> c.tipoContenuto().equals(tipo))) {
            throw new IllegalArgumentException("Tipo contenuto non valido");
        }
    }
}
