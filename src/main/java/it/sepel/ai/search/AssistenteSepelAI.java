package it.sepel.ai.search;

import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import it.sepel.ai.domain.TutorChatMessage;
import java.util.List;

public class AssistenteSepelAI {

    private static final Logger log = LoggerFactory.getLogger(AssistenteSepelAI.class);
    private final CoordinatoreRicercaAI coordinatore;
    private final SelettoreFontiAI selettore;
    private final CostruttoreContestoAI costruttoreContesto;
    private final GeneratoreRispostaAI generatoreRisposta;

    public AssistenteSepelAI(
            CoordinatoreRicercaAI coordinatore,
            SelettoreFontiAI selettore,
            CostruttoreContestoAI costruttoreContesto,
            GeneratoreRispostaAI generatoreRisposta) {
        this.coordinatore = Objects.requireNonNull(coordinatore);
        this.selettore = Objects.requireNonNull(selettore);
        this.costruttoreContesto = Objects.requireNonNull(costruttoreContesto);
        this.generatoreRisposta = Objects.requireNonNull(generatoreRisposta);
    }

    public RispostaAssistenteAI rispondi(String domanda) throws Exception {
        long start = System.currentTimeMillis();
        RisultatoRetrievalAI retrieval = coordinatore.cerca(domanda);
        return elaboraRisposta(retrieval, List.of(), List.of(), start);
    }

    public RispostaAssistenteAI rispondi(AnalisiDomandaAI analisi) throws Exception {
        return rispondi(analisi, List.of(), List.of());
    }

    public RispostaAssistenteAI rispondi(
            AnalisiDomandaAI analisi,
            List<TutorChatMessage> cronologia) throws Exception {
        return rispondi(analisi, cronologia, List.of());
    }

    public RispostaAssistenteAI rispondi(
            AnalisiDomandaAI analisi,
            List<TutorChatMessage> cronologia,
            List<FonteContestoAI> memoria) throws Exception {
        long start = System.currentTimeMillis();
        RisultatoRetrievalAI retrieval = coordinatore.cerca(analisi);
        return elaboraRisposta(retrieval, cronologia, memoria, start);
    }

    private RispostaAssistenteAI elaboraRisposta(
            RisultatoRetrievalAI retrieval,
            List<TutorChatMessage> cronologia,
            List<FonteContestoAI> memoria,
            long start) throws Exception {
        RisultatoRerankingAI selezione = selettore.seleziona(retrieval);
        ContestoRispostaAI contesto;
        if (costruttoreContesto instanceof CostruttoreContestoBilanciatoAI bilanciato
                && memoria != null && !memoria.isEmpty()) {
            contesto = bilanciato.costruisci(selezione, memoria);
        } else {
            contesto = costruttoreContesto.costruisci(selezione);
        }
        RispostaGenerataAI risposta = generatoreRisposta.genera(contesto, cronologia);
        long tempo = System.currentTimeMillis() - start;
        log.info("SEPEL AI | STRATEGIA [{}] | CANDIDATI [{}] | SELEZIONATI [{}] | CONTESTO [{}] | CITATI [{}] | MEMORIA DISPONIBILE [{}] | TEMPO [{} ms]",
                selettore.getClass().getSimpleName(),
                retrieval.candidati().size(),
                selezione.fonti().size(),
                contesto.fonti().size(),
                risposta.fontiCitate().size(),
                memoria == null ? 0 : memoria.size(),
                tempo);
        return new RispostaAssistenteAI(
                retrieval,
                selezione,
                contesto,
                risposta,
                tempo);
    }
}
