package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CoordinatoreRicercaAI {

    private static final Logger log = LoggerFactory.getLogger(CoordinatoreRicercaAI.class);
    private final AnalizzatoreDomandaAI analizzatore;
    private final GeneratoreEmbeddingDomandaAI generatoreEmbedding;
    private final MotoreRicercaAI motoreRicerca;
    private final RicercaRiferimentiAI ricercaRiferimenti;
    private final RicercaArticoliAI ricercaArticoli;
    private final CaricatoreMetadatiAI caricatoreMetadati;
    private final DeduplicatoreFontiAI deduplicatore;

    public CoordinatoreRicercaAI(
            AnalizzatoreDomandaAI analizzatore,
            GeneratoreEmbeddingDomandaAI generatoreEmbedding,
            MotoreRicercaAI motoreRicerca,
            RicercaRiferimentiAI ricercaRiferimenti,
            RicercaArticoliAI ricercaArticoli,
            CaricatoreMetadatiAI caricatoreMetadati,
            DeduplicatoreFontiAI deduplicatore) {
        this.analizzatore = Objects.requireNonNull(analizzatore);
        this.generatoreEmbedding = Objects.requireNonNull(generatoreEmbedding);
        this.motoreRicerca = Objects.requireNonNull(motoreRicerca);
        this.ricercaRiferimenti = Objects.requireNonNull(ricercaRiferimenti);
        this.ricercaArticoli = Objects.requireNonNull(ricercaArticoli);
        this.caricatoreMetadati = Objects.requireNonNull(caricatoreMetadati);
        this.deduplicatore = Objects.requireNonNull(deduplicatore);
    }

    public RisultatoRetrievalAI cerca(String domanda) throws Exception {
        long inizio = System.currentTimeMillis();
        AnalisiDomandaAI analisi = analizzatore.analizza(domanda);
        long tempoAnalisi = System.currentTimeMillis() - inizio;
        return eseguiRicerca(analisi, tempoAnalisi);
    }

    public RisultatoRetrievalAI cerca(AnalisiDomandaAI analisi) throws Exception {
        return eseguiRicerca(analisi, 0);
    }

    private RisultatoRetrievalAI eseguiRicerca(
            AnalisiDomandaAI analisi,
            long tempoAnalisi) throws Exception {
        Objects.requireNonNull(analisi, "Analisi domanda assente");
        long inizio = System.currentTimeMillis();
        long start = System.currentTimeMillis();
        RisultatoRetrievalAI consultazione = tentaConsultazionePuntuale(
                analisi, start, tempoAnalisi);
        if (consultazione != null) {
            return consultazione;
        }
        List<Float> embedding = generatoreEmbedding.genera(analisi.domandaSemantica());
        long tempoEmbedding = System.currentTimeMillis() - start;
        start = System.currentTimeMillis();
        var risultatiIbridi = motoreRicerca.ricercaIbridaTutteTipologie(
                analisi.ricercaTestuale(),
                embedding,
                List.of(),
                List.of(),
                analisi.classificazioni());
        Map<String, CandidatoRicercaAI> candidati = new LinkedHashMap<>();
        for (List<RisultatoRicercaAI> risultati : risultatiIbridi.values()) {
            for (RisultatoRicercaAI risultato : risultati) {
                String id = risultato.chunk().getIdDocumento();
                CandidatoRicercaAI candidato = candidati.computeIfAbsent(
                        id, CandidatoRicercaAI::new);
                candidato.aggiungiRisultatoIbrido(risultato);
            }
        }
        long tempoRicercaIbrida = System.currentTimeMillis() - start;
        log.info("CANDIDATI RICERCA IBRIDA: {}", candidati.size());
        start = System.currentTimeMillis();
        List<RisultatoRiferimentoAI> risultatiRiferimenti
                = ricercaRiferimenti.cercaTutti(analisi.riferimentiGiuridici());
        integraRiferimenti(candidati, risultatiRiferimenti);
        long tempoRiferimenti = System.currentTimeMillis() - start;
        log.info("CANDIDATI DOPO RIFERIMENTI: {}", candidati.size());
        start = System.currentTimeMillis();
        caricaMetadati(candidati);
        long tempoMetadati = System.currentTimeMillis() - start;
        start = System.currentTimeMillis();
        int primaDeduplicazione = candidati.size();
        List<CandidatoRicercaAI> candidatiFinali = deduplica(candidati);
        long tempoDeduplicazione = System.currentTimeMillis() - start;
        long tempoComplessivo = tempoAnalisi + System.currentTimeMillis() - inizio;
        log.info("RETRIEVAL COMPLETATO | PRIMA DEDUPLICAZIONE [{}] | DOPO [{}] | TEMPO [{} ms]",
                primaDeduplicazione, candidatiFinali.size(), tempoComplessivo);
        return new RisultatoRetrievalAI(
                analisi,
                List.copyOf(candidatiFinali),
                List.copyOf(risultatiRiferimenti),
                primaDeduplicazione,
                tempoAnalisi,
                tempoEmbedding,
                tempoRicercaIbrida,
                tempoRiferimenti,
                tempoMetadati,
                tempoDeduplicazione,
                tempoComplessivo);
    }

    private void integraRiferimenti(
            Map<String, CandidatoRicercaAI> candidati,
            List<RisultatoRiferimentoAI> risultati) throws Exception {
        for (RisultatoRiferimentoAI risultato : risultati) {
            RiferimentoGiuridicoAI riferimento = risultato.riferimento();
            for (DocumentoAI documento : risultato.documenti()) {
                String id = documento.getIdDocumento();
                CandidatoRicercaAI candidato = candidati.computeIfAbsent(
                        id, CandidatoRicercaAI::new);
                candidato.aggiungiRiferimento(riferimento);
                if ("NORMATIVA".equals(documento.getTipoContenuto())
                        && riferimento.articolo() != null
                        && !riferimento.articolo().isBlank()) {
                    RisultatoArticoloAI articolo = ricercaArticoli.cerca(
                            id, riferimento.articolo());
                    candidato.aggiungiArticolo(articolo);
                }
            }
        }
    }

    private void caricaMetadati(
            Map<String, CandidatoRicercaAI> candidati) throws Exception {
        Map<String, DocumentoAI> documenti = caricatoreMetadati.carica(
                new ArrayList<>(candidati.keySet()));
        for (CandidatoRicercaAI candidato : candidati.values()) {
            DocumentoAI documento = documenti.get(candidato.getIdDocumento());
            if (documento == null) {
                throw new IllegalStateException(
                        "Metadati mancanti: " + candidato.getIdDocumento());
            }
            candidato.setDocumento(documento);
        }
    }

    private List<CandidatoRicercaAI> deduplica(
            Map<String, CandidatoRicercaAI> candidati) {
        List<DocumentoAI> documenti = candidati.values().stream()
                .map(CandidatoRicercaAI::getDocumento)
                .toList();
        List<GruppoFontiAI> gruppi = deduplicatore.raggruppa(documenti);
        List<CandidatoRicercaAI> risultati = new ArrayList<>();
        for (GruppoFontiAI gruppo : gruppi) {
            CandidatoRicercaAI principale = candidati.get(
                    gruppo.principale().getIdDocumento());
            for (DocumentoAI alternativa : gruppo.alternative()) {
                principale.aggiungiAlternativa(candidati.get(
                        alternativa.getIdDocumento()));
            }
            risultati.add(principale);
        }
        return risultati;
    }

    private RisultatoRetrievalAI tentaConsultazionePuntuale(
            AnalisiDomandaAI analisi,
            long start,
            long tempoAnalisi) throws Exception {
        if (analisi.tipoRichiesta() != TipoRichiestaAI.CONSULTAZIONE_PUNTUALE
                || !analisi.disciplinaAttuale()) {
            return null;
        }
        List<RiferimentoGiuridicoAI> espliciti = analisi.riferimentiGiuridici().stream()
                .filter(r -> r.origine() == OrigineRiferimentoAI.ESPLICITO)
                .toList();
        if (espliciti.size() != 1) {
            return null;
        }
        RiferimentoGiuridicoAI riferimento = espliciti.get(0);
        if (!"NORMATIVA".equals(riferimento.tipoContenuto())
                || riferimento.articolo() == null
                || riferimento.articolo().isBlank()) {
            return null;
        }
        long startRiferimenti = System.currentTimeMillis();
        List<RisultatoRiferimentoAI> risultati = ricercaRiferimenti.cercaTutti(
                List.of(riferimento));
        if (risultati.size() != 1) {
            return null;
        }
        RisultatoRiferimentoAI risultato = risultati.get(0);
        if (risultato.esito() != EsitoRiferimentoAI.UNIVOCO
                || risultato.documenti().size() != 1) {
            return null;
        }
        var documento = risultato.documenti().get(0);
        RisultatoArticoloAI articolo = ricercaArticoli.cerca(
                documento.getIdDocumento(),
                riferimento.articolo());
        if (articolo.esito() != EsitoArticoloAI.TROVATO
                || articolo.parti().size() != 1
                || articolo.parti().get(0).getTesto() == null
                || articolo.parti().get(0).getTesto().isBlank()) {
            return null;
        }
        CandidatoRicercaAI candidato = new CandidatoRicercaAI(
                documento.getIdDocumento());
        candidato.setDocumento(documento);
        candidato.aggiungiRiferimento(riferimento);
        candidato.aggiungiArticolo(articolo);
        long tempoRiferimenti = System.currentTimeMillis() - startRiferimenti;
        long tempoComplessivo = tempoAnalisi + System.currentTimeMillis() - start;
        log.info("CONSULTAZIONE PUNTUALE | DOCUMENTO [{}] | ARTICOLO [{}] | TEMPO [{} ms]",
                documento.getIdDocumento(),
                riferimento.articolo(),
                tempoComplessivo);
        return new RisultatoRetrievalAI(
                analisi,
                List.of(candidato),
                risultati,
                1,
                tempoAnalisi,
                0,
                0,
                tempoRiferimenti,
                0,
                0,
                tempoComplessivo);
    }
}
