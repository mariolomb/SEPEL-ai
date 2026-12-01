package it.sepel.ai.search;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SelettoreAlgoritmicoAI implements SelettoreFontiAI {

    private static final Logger log = LoggerFactory.getLogger(SelettoreAlgoritmicoAI.class);

    @Override
    public RisultatoRerankingAI seleziona(RisultatoRetrievalAI retrieval) {
        long start = System.currentTimeMillis();
        Map<String, CandidatoRicercaAI> candidati = new LinkedHashMap<>();
        Map<String, String> gruppi = new LinkedHashMap<>();
        for (CandidatoRicercaAI c : retrieval.candidati()) {
            candidati.put(c.getIdDocumento(), c);
            gruppi.put(c.getIdDocumento(), c.getIdDocumento());
            for (CandidatoRicercaAI alternativa : c.getAlternative()) {
                candidati.put(alternativa.getIdDocumento(), alternativa);
                gruppi.put(alternativa.getIdDocumento(), c.getIdDocumento());
            }
        }
        Set<String> espliciti = new LinkedHashSet<>();
        Set<String> inferiti = new LinkedHashSet<>();
        for (RisultatoRiferimentoAI r : retrieval.risultatiRiferimenti()) {
            if (r.esito() != EsitoRiferimentoAI.UNIVOCO
                    || r.documenti().size() != 1) {
                continue;
            }
            String id = r.documenti().get(0).getIdDocumento();
            if (r.riferimento().origine() == OrigineRiferimentoAI.ESPLICITO) {
                espliciti.add(id);
            } else {
                inferiti.add(id);
            }
        }
        LocalDate limiteStorico = determinaLimiteStorico(retrieval.analisi());
        List<FonteSelezionataAI> risultati = new ArrayList<>();
        Set<String> idsSelezionati = new HashSet<>();
        Set<String> gruppiSelezionati = new HashSet<>();
        for (String id : espliciti) {
            CandidatoRicercaAI c = candidati.get(id);
            if (c != null && idsSelezionati.add(id)) {
                risultati.add(creaFonte(c, true, limiteStorico,
                        "Riferimento esplicito identificato univocamente"));
                gruppiSelezionati.add(gruppi.get(id));
            }
        }
        for (ConfigurazioneSelezioneAI.QuotaTipo quota : ConfigurazioneSelezioneAI.QUOTE) {
            List<CandidatoRicercaAI> perTipo = candidati.values().stream()
                    .filter(c -> quota.tipoContenuto().equals(
                            c.getDocumento().getTipoContenuto()))
                    .sorted(comparatore(inferiti, limiteStorico))
                    .toList();
            int selezionati = (int) risultati.stream()
                    .filter(f -> quota.tipoContenuto().equals(
                            f.candidato().getDocumento().getTipoContenuto()))
                    .count();
            for (CandidatoRicercaAI c : perTipo) {
                if (selezionati >= quota.maxDocumenti()) {
                    break;
                }
                String id = c.getIdDocumento();
                if (idsSelezionati.contains(id)
                        || gruppiSelezionati.contains(gruppi.get(id))) {
                    continue;
                }
                if (!c.haRisultatiIbridi() && !inferiti.contains(id)) {
                    continue;
                }
                risultati.add(creaFonte(c, false, limiteStorico,
                        inferiti.contains(id)
                        ? "Riferimento inferito identificato nell'archivio"
                        : "Selezione per posizione RRF nella tipologia"));
                idsSelezionati.add(id);
                gruppiSelezionati.add(gruppi.get(id));
                selezionati++;
            }
        }
        long tempo = System.currentTimeMillis() - start;
        log.info("SELEZIONE ALGORITMICA | CANDIDATI [{}] | FONTI [{}] | TEMPO [{} ms]",
                candidati.size(), risultati.size(), tempo);
        for (ConfigurazioneSelezioneAI.QuotaTipo quota : ConfigurazioneSelezioneAI.QUOTE) {
            long numero = risultati.stream()
                    .filter(f -> quota.tipoContenuto().equals(
                            f.candidato().getDocumento().getTipoContenuto()))
                    .count();
            log.info("SELEZIONE [{}] | FONTI [{}]", quota.tipoContenuto(), numero);
        }
        return new RisultatoRerankingAI(
                retrieval,
                List.copyOf(risultati),
                candidati.size(),
                0,
                0,
                tempo);
    }

    private Comparator<CandidatoRicercaAI> comparatore(
            Set<String> inferiti,
            LocalDate limiteStorico) {
        return Comparator
                .comparingInt((CandidatoRicercaAI c)
                        -> prioritaTemporale(c, limiteStorico))
                .thenComparingInt(c
                        -> inferiti.contains(c.getIdDocumento()) ? 0 : 1)
                .thenComparingInt(CandidatoRicercaAI::getMigliorePosizione)
                .thenComparing(
                        Comparator.comparingDouble(
                                CandidatoRicercaAI::getMigliorScoreRrf).reversed())
                .thenComparing(CandidatoRicercaAI::getIdDocumento);
    }

    private FonteSelezionataAI creaFonte(
            CandidatoRicercaAI c,
            boolean esplicito,
            LocalDate limiteStorico,
            String motivazione) {
        String ruolo = switch (c.getDocumento().getTipoContenuto()) {
            case "NORMATIVA", "GIURISPRUDENZA" ->
                "FONDAMENTALE";
            case "QUESITO", "PRASSI", "MODULO_GEMO" ->
                "OPERATIVA";
            default ->
                "INTERPRETATIVA";
        };
        if (limiteStorico != null && prioritaTemporale(c, limiteStorico) == 2) {
            ruolo = "RICOSTRUZIONE_STORICA";
            motivazione += " - Fonte successiva al periodo richiesto";
        }
        return new FonteSelezionataAI(
                c,
                0,
                ruolo,
                motivazione,
                esplicito);
    }

    private LocalDate determinaLimiteStorico(AnalisiDomandaAI a) {
        if (a.disciplinaAttuale()) {
            return null;
        }
        if (a.dataRiferimento() != null) {
            return LocalDate.parse(a.dataRiferimento());
        }
        if (a.annoRiferimento() != null) {
            return LocalDate.of(a.annoRiferimento(), 12, 31);
        }
        return null;
    }

    private int prioritaTemporale(
            CandidatoRicercaAI c,
            LocalDate limiteStorico) {
        if (limiteStorico == null) {
            return 0;
        }
        String data = c.getDocumento().getData();
        if (data == null || data.isBlank()) {
            return 1;
        }
        try {
            return LocalDate.parse(data).isAfter(limiteStorico) ? 2 : 0;
        } catch (Exception e) {
            return 1;
        }
    }
}
