package it.sepel.ai.search;

import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
        RisultatoRerankingAI selezione = selettore.seleziona(retrieval);
        ContestoRispostaAI contesto = costruttoreContesto.costruisci(selezione);
        RispostaGenerataAI risposta = generatoreRisposta.genera(contesto);
        long tempo = System.currentTimeMillis() - start;
        log.info("SEPEL AI | STRATEGIA [{}] | CANDIDATI [{}] | SELEZIONATI [{}] | CONTESTO [{}] | CITATI [{}] | TEMPO [{} ms]",
                selettore.getClass().getSimpleName(),
                retrieval.candidati().size(),
                selezione.fonti().size(),
                contesto.fonti().size(),
                risposta.fontiCitate().size(),
                tempo);
        return new RispostaAssistenteAI(
                retrieval,
                selezione,
                contesto,
                risposta,
                tempo);
    }
}
