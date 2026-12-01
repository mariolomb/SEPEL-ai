package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.util.List;

public record RisultatoArticoloAI(
        String idDocumento,
        String titoloDocumento,
        String articoloRichiesto,
        String articoloNormalizzato,
        EsitoArticoloAI esito,
        List<ParteDocumentoAI> parti) {

}
