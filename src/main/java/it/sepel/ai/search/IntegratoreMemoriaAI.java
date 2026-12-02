package it.sepel.ai.search;

import it.sepel.ai.indexing.TokenizerAI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class IntegratoreMemoriaAI {

    private static final Logger log = LoggerFactory.getLogger(IntegratoreMemoriaAI.class);
    private static final int MAX_TOKEN = ConfigurazioneSelezioneAI.MAX_TOKEN_CONTESTO;
    private static final int MAX_TOKEN_MEMORIA = 6000;
    private final TokenizerAI tokenizer;

    public IntegratoreMemoriaAI(TokenizerAI tokenizer) {
        this.tokenizer = Objects.requireNonNull(tokenizer);
    }

    public ContestoRispostaAI integra(
            ContestoRispostaAI contesto,
            List<FonteContestoAI> memoria) {
        if (memoria == null || memoria.isEmpty()) {
            return contesto;
        }
        long start = System.currentTimeMillis();
        List<FonteContestoAI> fonti = new ArrayList<>(contesto.fonti());
        StringBuilder testo = new StringBuilder(contesto.testoContesto());
        int tokenMemoria = 0;
        int aggiunte = 0;
        int numeroCodice = fonti.stream()
                .map(FonteContestoAI::codice)
                .filter(c -> c != null && c.matches("F\\d+"))
                .mapToInt(c -> Integer.parseInt(c.substring(1)))
                .max().orElse(0);
        for (int i = memoria.size() - 1; i >= 0; i--) {
            FonteContestoAI precedente = memoria.get(i);
            if (precedente.testo() == null || precedente.testo().isBlank()) {
                continue;
            }
            boolean presente = fonti.stream().anyMatch(f
                    -> f.idDocumento().equals(precedente.idDocumento())
                    && f.testo().contains(precedente.testo().strip()));
            if (presente) {
                continue;
            }
            String codice = "F" + (numeroCodice + 1);
            String blocco = creaBlocco(precedente, codice);
            int token = tokenizer.contaToken(blocco);
            if (tokenMemoria + token > MAX_TOKEN_MEMORIA) {
                continue;
            }
            if (tokenizer.contaToken(testo.toString() + blocco) > MAX_TOKEN) {
                continue;
            }
            FonteContestoAI fonte = new FonteContestoAI(
                    codice,
                    precedente.idDocumento(),
                    precedente.idContenuto(),
                    precedente.tipoContenuto(),
                    precedente.titolo(),
                    precedente.data(),
                    precedente.testo(),
                    precedente.modalitaRecupero(),
                    precedente.pertinenza(),
                    precedente.ruolo(),
                    token);
            fonti.add(fonte);
            testo.append(blocco);
            tokenMemoria += token;
            numeroCodice++;
            aggiunte++;
        }
        log.info("MEMORIA CHIARIMENTO | DISPONIBILI [{}] | AGGIUNTE [{}] | TOKEN [{}]",
                memoria.size(), aggiunte, tokenMemoria);
        return new ContestoRispostaAI(
                contesto.analisi(),
                List.copyOf(fonti),
                contesto.avvertenze(),
                testo.toString(),
                tokenizer.contaToken(testo.toString()),
                contesto.fontiEscluse(),
                contesto.tempoCostruzione() + System.currentTimeMillis() - start);
    }

    private String creaBlocco(FonteContestoAI fonte, String codice) {
        return "\n========== FONTE [" + codice + "] ==========\n"
                + "ID DOCUMENTO: " + fonte.idDocumento() + "\n"
                + "TIPOLOGIA: " + fonte.tipoContenuto() + "\n"
                + "TITOLO: " + fonte.titolo() + "\n"
                + "DATA: " + fonte.data() + "\n"
                + "PROVENIENZA: Fonte citata precedentemente nella conversazione\n"
                + "RUOLO INDICATIVO: " + fonte.ruolo() + "\n"
                + "MODALITA RECUPERO: " + fonte.modalitaRecupero() + "\n"
                + "TESTO:\n" + fonte.testo()
                + "\n========== FINE FONTE [" + codice + "] ==========\n";
    }
}
