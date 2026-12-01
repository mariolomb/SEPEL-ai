package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import it.sepel.ai.indexing.IndexManagerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RicercaRiferimentiAI {

    private static final Logger log = LoggerFactory.getLogger(RicercaRiferimentiAI.class);
    private static final int MAX_RISULTATI = 50;
    private static final Set<String> TIPI_AMMESSI = Set.of(
            "NORMATIVA", "GIURISPRUDENZA", "PRASSI");
    private final ElasticsearchClient client;

    public RicercaRiferimentiAI(ElasticsearchClient client) {
        this.client = Objects.requireNonNull(client);
    }

    public RisultatoRiferimentoAI cerca(RiferimentoGiuridicoAI riferimento) throws Exception {
        Objects.requireNonNull(riferimento);
        if (!riferimentoSufficiente(riferimento)) {
            return new RisultatoRiferimentoAI(riferimento,
                    EsitoRiferimentoAI.INSUFFICIENTE, 0, List.of());
        }
        List<Query> filtri = costruisciFiltri(riferimento);
        SearchResponse<DocumentoAI> response = client.search(s -> s
                .index(IndexManagerAI.INDICE_DOCUMENTI)
                .size(MAX_RISULTATI)
                .trackTotalHits(t -> t.enabled(true))
                .query(q -> q.bool(b -> b.filter(filtri)))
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
                        "aliasNumeroAtto",
                        "annoAtto",
                        "idOrgano",
                        "organo",
                        "idRegione",
                        "protocollo",
                        "protocolloNormalizzato",
                        "numeroGU",
                        "dataGU",
                        "classificazioni"))),
                DocumentoAI.class);
        if (response.timedOut() || response.shards().failed().intValue() > 0) {
            throw new IllegalStateException("Ricerca riferimento incompleta");
        }
        if (response.hits().total() == null) {
            throw new IllegalStateException("Totale risultati non disponibile");
        }
        long totale = response.hits().total().value();
        List<DocumentoAI> documenti = new ArrayList<>();
        for (Hit<DocumentoAI> hit : response.hits().hits()) {
            if (hit.source() == null || !hit.id().equals(hit.source().getIdDocumento())) {
                throw new IllegalStateException("Risultato riferimento non valido");
            }
            documenti.add(hit.source());
        }
        EsitoRiferimentoAI esito;
        if (totale == 0) {
            esito = EsitoRiferimentoAI.NON_TROVATO;
        } else if (totale == 1) {
            esito = EsitoRiferimentoAI.UNIVOCO;
        } else {
            esito = EsitoRiferimentoAI.MULTIPLO;
        }
        log.info("RIFERIMENTO [{}] | ORIGINE [{}] | ESITO [{}] | RISULTATI [{}] | TEMPO [{} ms]",
                riferimento.riferimentoOriginale(),
                riferimento.origine(),
                esito,
                totale,
                response.took());
        return new RisultatoRiferimentoAI(
                riferimento, esito, totale, List.copyOf(documenti));
    }

    public List<RisultatoRiferimentoAI> cercaTutti(
            List<RiferimentoGiuridicoAI> riferimenti) throws Exception {
        if (riferimenti == null || riferimenti.isEmpty()) {
            return List.of();
        }
        List<RisultatoRiferimentoAI> risultati = new ArrayList<>();
        for (RiferimentoGiuridicoAI riferimento : riferimenti) {
            risultati.add(cerca(riferimento));
        }
        return List.copyOf(risultati);
    }

    private List<Query> costruisciFiltri(RiferimentoGiuridicoAI r) {
        List<Query> filtri = new ArrayList<>();
        aggiungiTermine(filtri, "tipoContenuto", r.tipoContenuto());
        aggiungiTermine(filtri, "idNaturaAtto", r.idNaturaAtto());
        aggiungiTermine(filtri, "idOrgano", r.idOrgano());
        aggiungiTermine(filtri, "annoAtto", r.annoAtto());
        aggiungiTermine(filtri, "data", r.dataAtto());
        String numero = NormalizzatoreRiferimentiAI.normalizzaNumeroAtto(r.numeroAtto());
        if (numero != null) {
            List<String> alias = NormalizzatoreRiferimentiAI.generaAliasNumeroAtto(
                    r.numeroAtto(), r.annoAtto(), r.tipoContenuto());
            List<FieldValue> valori = alias.stream()
                    .map(FieldValue::of)
                    .toList();
            filtri.add(Query.of(q -> q.terms(t -> t
                    .field("aliasNumeroAtto")
                    .terms(v -> v.value(valori)))));
        }
        aggiungiTermine(filtri, "protocolloNormalizzato",
                NormalizzatoreRiferimentiAI.normalizzaProtocollo(r.protocollo()));
        return filtri;
    }

    private void aggiungiTermine(List<Query> filtri, String campo, String valore) {
        if (valore != null && !valore.isBlank()) {
            filtri.add(Query.of(q -> q.term(t -> t
                    .field(campo)
                    .value(valore))));
        }
    }

    private void aggiungiTermine(List<Query> filtri, String campo, Integer valore) {
        if (valore != null) {
            filtri.add(Query.of(q -> q.term(t -> t
                    .field(campo)
                    .value(valore.longValue()))));
        }
    }

    private boolean riferimentoSufficiente(RiferimentoGiuridicoAI r) {
        if (r.tipoContenuto() == null || !TIPI_AMMESSI.contains(r.tipoContenuto())) {
            return false;
        }
        boolean numero = NormalizzatoreRiferimentiAI.normalizzaNumeroAtto(r.numeroAtto()) != null;
        boolean protocollo = NormalizzatoreRiferimentiAI.normalizzaProtocollo(r.protocollo()) != null;
        boolean data = r.dataAtto() != null && !r.dataAtto().isBlank();
        boolean anno = r.annoAtto() != null;
        return switch (r.tipoContenuto()) {
            case "NORMATIVA" ->
                r.idNaturaAtto() != null
                && ((numero && (anno || data)) || data);
            case "GIURISPRUDENZA" ->
                r.idOrgano() != null
                && ((numero && (anno || data)) || data);
            case "PRASSI" ->
                protocollo
                || (numero && (anno || data))
                || (data && r.idNaturaAtto() != null);
            default ->
                false;
        };
    }
}
