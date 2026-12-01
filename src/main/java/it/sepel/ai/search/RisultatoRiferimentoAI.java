package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.List;

public record RisultatoRiferimentoAI(
        RiferimentoGiuridicoAI riferimento,
        EsitoRiferimentoAI esito,
        long totaleRisultati,
        List<DocumentoAI> documenti) {

}
