package it.sepel.ai.search;

import it.sepel.ai.domain.QueryAnalysis;
import it.sepel.ai.domain.TutorChatMessage;
import it.sepel.ai.domain.TutorChatSession;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import it.sepel.ai.indexing.TokenizerAI;

public class GestoreConversazioneAI {

    private static final Logger log = LoggerFactory.getLogger(GestoreConversazioneAI.class);
    private final AnalizzatoreDomandaAI analizzatore;
    private final AssistenteSepelAI assistente;
    private final GeneratoreRispostaAI generatoreRisposta;
    private final IntegratoreMemoriaAI integratoreMemoria;

    public GestoreConversazioneAI(
            AnalizzatoreDomandaAI analizzatore,
            AssistenteSepelAI assistente,
            GeneratoreRispostaAI generatoreRisposta) {
        this.analizzatore = Objects.requireNonNull(analizzatore);
        this.assistente = Objects.requireNonNull(assistente);
        this.generatoreRisposta = Objects.requireNonNull(generatoreRisposta);
        this.integratoreMemoria = new IntegratoreMemoriaAI(new TokenizerAI());
    }

    public RispostaConversazionaleAI rispondi(
            String domanda,
            TutorChatSession sessione) throws Exception {
        Objects.requireNonNull(sessione, "Sessione assente");
        if (domanda == null || domanda.isBlank()) {
            throw new IllegalArgumentException("Domanda non valida");
        }
        synchronized (sessione) {
            return elabora(domanda, sessione);
        }
    }

    private RispostaConversazionaleAI elabora(
            String domanda,
            TutorChatSession sessione) throws Exception {
        long start = System.currentTimeMillis();
        List<TutorChatMessage> cronologia = sessione.getContextMessages();
        AnalisiConversazionaleAI analisi = analizzatore.analizzaConversazione(
                domanda, cronologia);
        QueryAnalysis.Type tipo = analisi.tipoMessaggio();
        log.info("CONVERSAZIONE | SESSIONE [{}] | TIPO [{}] | CONTESTO PRECEDENTE [{}]",
                sessione.getId(), tipo, sessione.hasContestoAI());
        if (tipo == QueryAnalysis.Type.CLARIFICATION
                && sessione.hasContestoAI()) {
            return gestisciChiarimento(domanda, sessione, analisi, cronologia, start);
        }
        if (analisi.analisi() == null) {
            log.warn("ANALISI GIURIDICA ASSENTE: esecuzione analisi di recupero");
            String autonoma = analisi.domandaAutonoma();
            if (autonoma == null || autonoma.isBlank()) {
                autonoma = domanda;
            }
            AnalisiDomandaAI analisiGiuridica = analizzatore.analizza(autonoma);
            analisi = new AnalisiConversazionaleAI(
                    tipo,
                    autonoma,
                    analisiGiuridica,
                    analisi.tokenInput(),
                    analisi.tokenOutput());
        }
        List<TutorChatMessage> storia = tipo == QueryAnalysis.Type.NEW_QUESTION
                ? List.of() : cronologia;
        List<FonteContestoAI> memoria = tipo == QueryAnalysis.Type.NEW_QUESTION
                ? List.of() : sessione.getFontiCitateAI();
        log.info("CONVERSAZIONE | TIPO [{}] | FONTI IN MEMORIA [{}]",
                tipo, memoria.size());
        RispostaAssistenteAI elaborazione = assistente.rispondi(
                analisi.analisi(), storia, memoria);
        long tempo = System.currentTimeMillis() - start;
        log.info("CONVERSAZIONE | TIPO [{}] | RICERCA [SI] | TEMPO [{} ms]",
                tipo, tempo);
        return new RispostaConversazionaleAI(
                tipo,
                domanda,
                analisi.domandaAutonoma(),
                analisi,
                elaborazione,
                elaborazione.contesto(),
                elaborazione.risposta(),
                true,
                tempo);
    }

    private RispostaConversazionaleAI gestisciChiarimento(
            String domanda,
            TutorChatSession sessione,
            AnalisiConversazionaleAI analisi,
            List<TutorChatMessage> cronologia,
            long start) throws Exception {
        ContestoRispostaAI precedente = sessione.getUltimoContestoAI();
        AnalisiDomandaAI a = precedente.analisi();
        AnalisiDomandaAI nuovaAnalisi = new AnalisiDomandaAI(
                domanda,
                a.domandaSemantica(),
                a.ricercaTestuale(),
                a.fattispecie(),
                a.sinonimi(),
                a.fattispecieDistinte(),
                a.riferimentiNormativi(),
                a.riferimentiGiurisprudenziali(),
                a.classificazioni(),
                a.disciplinaAttuale(),
                a.dataRiferimento(),
                a.annoRiferimento(),
                a.periodoRiferimento(),
                a.sottodomande(),
                a.riferimentiGiuridici(),
                a.tipoRichiesta());
        ContestoRispostaAI contesto = new ContestoRispostaAI(
                nuovaAnalisi,
                precedente.fonti(),
                precedente.avvertenze(),
                precedente.testoContesto(),
                precedente.numeroToken(),
                precedente.fontiEscluse(),
                0);
        contesto = integratoreMemoria.integra(
                contesto, sessione.getFontiCitateAI());
        RispostaGenerataAI risposta = generatoreRisposta.genera(
                contesto, cronologia);
        long tempo = System.currentTimeMillis() - start;
        log.info("CONVERSAZIONE | TIPO [CLARIFICATION] | RICERCA [NO] | FONTI [{}] | TEMPO [{} ms]",
                contesto.fonti().size(), tempo);
        return new RispostaConversazionaleAI(
                QueryAnalysis.Type.CLARIFICATION,
                domanda,
                analisi.domandaAutonoma(),
                analisi,
                null,
                contesto,
                risposta,
                false,
                tempo);
    }
}
