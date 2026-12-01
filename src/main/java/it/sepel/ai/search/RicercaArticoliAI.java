package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.GetResponse;
import it.sepel.ai.indexing.IndexManagerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RicercaArticoliAI {

    private static final Logger log = LoggerFactory.getLogger(RicercaArticoliAI.class);
    private final ElasticsearchClient client;

    public RicercaArticoliAI(ElasticsearchClient client) {
        this.client = Objects.requireNonNull(client);
    }

    public RisultatoArticoloAI cerca(String idDocumento, String articolo) throws Exception {
        String normalizzato = NormalizzatoreArticoliAI.normalizza(articolo);
        if (idDocumento == null || !idDocumento.startsWith("NORMATIVA:")
                || normalizzato == null) {
            return new RisultatoArticoloAI(idDocumento, null, articolo,
                    normalizzato, EsitoArticoloAI.RIFERIMENTO_NON_VALIDO, List.of());
        }
        GetResponse<DocumentoAI> response = client.get(g -> g
                .index(IndexManagerAI.INDICE_DOCUMENTI)
                .id(idDocumento)
                .sourceIncludes("idDocumento", "titolo", "tipoContenuto", "parti"),
                DocumentoAI.class);
        if (!response.found()) {
            return new RisultatoArticoloAI(idDocumento, null, articolo,
                    normalizzato, EsitoArticoloAI.DOCUMENTO_ASSENTE, List.of());
        }
        DocumentoAI documento = response.source();
        if (documento == null || !idDocumento.equals(documento.getIdDocumento())) {
            throw new IllegalStateException("Documento Elasticsearch non valido");
        }
        if (!"NORMATIVA".equals(documento.getTipoContenuto())) {
            return new RisultatoArticoloAI(idDocumento, documento.getTitolo(),
                    articolo, normalizzato, EsitoArticoloAI.RIFERIMENTO_NON_VALIDO, List.of());
        }
        if (documento.getParti() == null || documento.getParti().isEmpty()) {
            return new RisultatoArticoloAI(idDocumento, documento.getTitolo(),
                    articolo, normalizzato, EsitoArticoloAI.DOCUMENTO_NON_STRUTTURATO, List.of());
        }
        List<ParteDocumentoAI> risultati = new ArrayList<>();
        int articoliPresenti = 0;
        for (ParteDocumentoAI parte : documento.getParti()) {
            if (!isParteArticolo(parte)) {
                continue;
            }
            articoliPresenti++;
            String numero = NormalizzatoreArticoliAI.normalizza(parte.getTitolo());
            if (normalizzato.equals(numero)) {
                risultati.add(parte);
            }
        }
        EsitoArticoloAI esito;
        if (articoliPresenti == 0) {
            esito = EsitoArticoloAI.DOCUMENTO_NON_STRUTTURATO;
        } else if (risultati.isEmpty()) {
            esito = EsitoArticoloAI.NON_TROVATO;
        } else if (risultati.size() == 1) {
            esito = EsitoArticoloAI.TROVATO;
        } else {
            esito = EsitoArticoloAI.MULTIPLO;
        }
        log.info("DOCUMENTO [{}] | ARTICOLO [{}] | ESITO [{}] | RISULTATI [{}]",
                idDocumento, normalizzato, esito, risultati.size());
        return new RisultatoArticoloAI(
                idDocumento, documento.getTitolo(), articolo,
                normalizzato, esito, List.copyOf(risultati));
    }

    private boolean isParteArticolo(ParteDocumentoAI parte) {
        if (parte == null) {
            return false;
        }
        if ("Articolo".equalsIgnoreCase(parte.getTipoParte())) {
            return true;
        }
        String titolo = parte.getTitolo();
        if (titolo == null || titolo.isBlank()) {
            return false;
        }
        return titolo.trim().matches(
                "(?iu)^(?:articolo\\s+|art\\.?\\s*)\\d+.*$");
    }
}
