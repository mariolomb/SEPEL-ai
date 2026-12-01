package it.sepel.ai.search;

import it.sepel.ai.indexing.TokenizerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CostruttoreContestoAI {

    private static final Logger log = LoggerFactory.getLogger(CostruttoreContestoAI.class);
    private static final int MAX_TOKEN_CONTESTO = 60000;
    private static final int MAX_TOKEN_DOCUMENTO = 12000;
    private final CaricatoreDocumentiAI caricatore;
    private final TokenizerAI tokenizer;

    private record TestoFonte(String testo, String modalita) {

    }

    public CostruttoreContestoAI(
            CaricatoreDocumentiAI caricatore,
            TokenizerAI tokenizer) {
        this.caricatore = Objects.requireNonNull(caricatore);
        this.tokenizer = Objects.requireNonNull(tokenizer);
    }

    public ContestoRispostaAI costruisci(RisultatoRerankingAI reranking) throws Exception {
        long start = System.currentTimeMillis();
        List<FonteContestoAI> fonti = new ArrayList<>();
        List<String> avvertenze = costruisciAvvertenze(reranking.retrieval());
        StringBuilder contesto = new StringBuilder();
        int esclusi = 0;
        for (FonteSelezionataAI selezione : reranking.fonti()) {
            CandidatoRicercaAI candidato = selezione.candidato();
            DocumentoAI documento = caricatore.carica(candidato.getIdDocumento());
            String codice = "F" + (fonti.size() + 1);
            TestoFonte testo = recuperaTesto(documento, candidato);
            if (testo.testo().isBlank()) {
                esclusi++;
                avvertenze.add("Testo non disponibile: " + documento.getTitolo());
                continue;
            }
            String blocco = costruisciBlocco(codice, documento, selezione, testo);
            if (tokenizer.contaToken(contesto.toString() + blocco) > MAX_TOKEN_CONTESTO
                    && !selezione.riferimentoEsplicitoVerificato()) {
                testo = recuperaEstratti(candidato);
                blocco = costruisciBlocco(codice, documento, selezione, testo);
            }
            int tokenTotali = tokenizer.contaToken(contesto.toString() + blocco);
            if (testo.testo().isBlank() || tokenTotali > MAX_TOKEN_CONTESTO) {
                esclusi++;
                if (selezione.riferimentoEsplicitoVerificato()) {
                    avvertenze.add("Fonte esplicita non inclusa per limiti di contesto: "
                            + documento.getTitolo());
                }
                continue;
            }
            int tokenFonte = tokenizer.contaToken(blocco);
            contesto.append(blocco);
            fonti.add(new FonteContestoAI(
                    codice,
                    documento.getIdDocumento(),
                    documento.getIdContenuto(),
                    documento.getTipoContenuto(),
                    documento.getTitolo(),
                    documento.getData(),
                    testo.testo(),
                    testo.modalita(),
                    selezione.pertinenza(),
                    selezione.ruolo(),
                    tokenFonte));
            log.info("FONTE [{}] | DOCUMENTO [{}] | MODALITA [{}] | TOKEN [{}]",
                    codice, documento.getIdDocumento(), testo.modalita(), tokenFonte);
        }
        int numeroToken = tokenizer.contaToken(contesto.toString());
        long tempo = System.currentTimeMillis() - start;
        log.info("CONTESTO | FONTI [{}] | ESCLUSE [{}] | TOKEN [{}] | TEMPO [{} ms]",
                fonti.size(), esclusi, numeroToken, tempo);
        return new ContestoRispostaAI(
                reranking.retrieval().analisi(),
                List.copyOf(fonti),
                List.copyOf(avvertenze),
                contesto.toString(),
                numeroToken,
                esclusi,
                tempo);
    }

    private TestoFonte recuperaTesto(
            DocumentoAI documento, CandidatoRicercaAI candidato) {
        if ("NORMATIVA".equals(documento.getTipoContenuto())
                && documento.getParti() != null
                && !documento.getParti().isEmpty()) {
            TestoFonte articoli = recuperaArticoli(documento, candidato);
            if (!articoli.testo().isBlank()) {
                if (tokenizer.contaToken(articoli.testo()) <= MAX_TOKEN_DOCUMENTO
                        || candidato.haRiferimentiEspliciti()) {
                    return articoli;
                }
                return recuperaEstratti(candidato);
            }
        }
        String testoIntegrale = costruisciTestoIntegrale(documento);
        if (!testoIntegrale.isBlank()
                && tokenizer.contaToken(testoIntegrale) <= MAX_TOKEN_DOCUMENTO) {
            return new TestoFonte(testoIntegrale, "INTEGRALE");
        }
        TestoFonte estratti = recuperaEstratti(candidato);
        if (!estratti.testo().isBlank()) {
            return estratti;
        }
        return new TestoFonte(
                limitaToken(testoIntegrale, MAX_TOKEN_DOCUMENTO),
                "ESTRATTI");
    }

    private TestoFonte recuperaArticoli(
            DocumentoAI documento, CandidatoRicercaAI candidato) {
        Map<Integer, ParteDocumentoAI> parti = new LinkedHashMap<>();
        boolean esplicitiPresenti = candidato.haRiferimentiEspliciti();
        for (RisultatoArticoloAI risultato : candidato.getArticoli()) {
            if (risultato.esito() != EsitoArticoloAI.TROVATO
                    && risultato.esito() != EsitoArticoloAI.MULTIPLO) {
                continue;
            }
            for (ParteDocumentoAI parte : risultato.parti()) {
                if (parte.getIdParte() != null) {
                    parti.putIfAbsent(parte.getIdParte(), parte);
                }
            }
        }
        if (!esplicitiPresenti || parti.isEmpty()) {
            for (RisultatoRicercaAI risultato : candidato.getRisultatiIbridi()) {
                Integer idParte = risultato.chunk().getIdParte();
                if (idParte == null) {
                    continue;
                }
                for (ParteDocumentoAI parte : documento.getParti()) {
                    if (idParte.equals(parte.getIdParte())) {
                        parti.putIfAbsent(idParte, parte);
                        break;
                    }
                }
            }
        }
        StringBuilder testo = new StringBuilder();
        for (ParteDocumentoAI parte : parti.values()) {
            aggiungiParte(testo, parte);
        }
        return new TestoFonte(testo.toString(), "ARTICOLI");
    }

    private String costruisciTestoIntegrale(DocumentoAI documento) {
        StringBuilder testo = new StringBuilder();
        if (documento.getTesto() != null && !documento.getTesto().isBlank()) {
            testo.append(documento.getTesto()).append("\n\n");
        }
        if (documento.getParti() != null) {
            for (ParteDocumentoAI parte : documento.getParti()) {
                aggiungiParte(testo, parte);
            }
        }
        return testo.toString();
    }

    private void aggiungiParte(StringBuilder testo, ParteDocumentoAI parte) {
        if (parte.getTesto() == null || parte.getTesto().isBlank()) {
            return;
        }
        if (parte.getTitolo() != null) {
            testo.append(parte.getTitolo()).append("\n\n");
        }
        testo.append(parte.getTesto()).append("\n\n");
    }

    private TestoFonte recuperaEstratti(CandidatoRicercaAI candidato) {
        StringBuilder testo = new StringBuilder();
        Set<String> chunks = new LinkedHashSet<>();
        for (RisultatoArticoloAI articolo : candidato.getArticoli()) {
            for (ParteDocumentoAI parte : articolo.parti()) {
                aggiungiParte(testo, parte);
            }
        }
        for (RisultatoRicercaAI risultato : candidato.getRisultatiIbridi()) {
            DocumentoChunk chunk = risultato.chunk();
            if (!chunks.add(chunk.getId())) {
                continue;
            }
            if (chunk.getTestoChunk() == null || chunk.getTestoChunk().isBlank()) {
                continue;
            }
            if (chunk.getTitoloParte() != null) {
                testo.append(chunk.getTitoloParte()).append("\n\n");
            }
            testo.append(chunk.getTestoChunk()).append("\n\n");
        }
        return new TestoFonte(
                limitaToken(testo.toString(), MAX_TOKEN_DOCUMENTO),
                "ESTRATTI");
    }

    private String limitaToken(String testo, int limite) {
        if (testo == null || testo.isBlank()) {
            return "";
        }
        if (tokenizer.contaToken(testo) <= limite) {
            return testo;
        }
        String suffisso = "\n[TESTO PARZIALE]";
        int inizio = 0;
        int fine = testo.length();
        while (inizio < fine) {
            int medio = (inizio + fine + 1) / 2;
            if (tokenizer.contaToken(testo.substring(0, medio) + suffisso) <= limite) {
                inizio = medio;
            } else {
                fine = medio - 1;
            }
        }
        if (inizio > 0 && Character.isHighSurrogate(testo.charAt(inizio - 1))) {
            inizio--;
        }
        while (inizio > 0
                && tokenizer.contaToken(testo.substring(0, inizio) + suffisso) > limite) {
            inizio--;
        }
        return testo.substring(0, inizio) + suffisso;
    }

    private String costruisciBlocco(
            String codice,
            DocumentoAI documento,
            FonteSelezionataAI selezione,
            TestoFonte testo) {
        return "\n========== FONTE [" + codice + "] ==========\n"
                + "ID DOCUMENTO: " + documento.getIdDocumento() + "\n"
                + "TIPOLOGIA: " + documento.getTipoContenuto() + "\n"
                + "TITOLO: " + documento.getTitolo() + "\n"
                + "DATA: " + documento.getData() + "\n"
                + "AUTORE: " + documento.getAutore() + "\n"
                + "RUOLO: " + selezione.ruolo() + "\n"
                + "MODALITA RECUPERO: " + testo.modalita() + "\n"
                + "TESTO:\n" + testo.testo()
                + "\n========== FINE FONTE [" + codice + "] ==========\n";
    }

    private List<String> costruisciAvvertenze(RisultatoRetrievalAI retrieval) {
        List<String> avvertenze = new ArrayList<>();
        for (RisultatoRiferimentoAI r : retrieval.risultatiRiferimenti()) {
            if (r.riferimento().origine() == OrigineRiferimentoAI.ESPLICITO
                    && r.esito() != EsitoRiferimentoAI.UNIVOCO) {
                avvertenze.add("Riferimento esplicito: "
                        + r.riferimento().riferimentoOriginale()
                        + " - Esito: " + r.esito());
            }
        }
        for (CandidatoRicercaAI candidato : retrieval.candidati()) {
            List<CandidatoRicercaAI> versioni = new ArrayList<>();
            versioni.add(candidato);
            versioni.addAll(candidato.getAlternative());
            for (CandidatoRicercaAI versione : versioni) {
                if (!versione.haRiferimentiEspliciti()) {
                    continue;
                }
                for (RisultatoArticoloAI articolo : versione.getArticoli()) {
                    if (articolo.esito() != EsitoArticoloAI.TROVATO) {
                        avvertenze.add("Articolo "
                                + articolo.articoloRichiesto()
                                + " del documento "
                                + versione.getIdDocumento()
                                + " - Esito: " + articolo.esito());
                    }
                }
            }
        }
        return avvertenze;
    }
}
