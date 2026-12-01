package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.List;

public record GruppoFontiAI(
        String chiaveGiuridica,
        DocumentoAI principale,
        List<DocumentoAI> alternative) {

    public int numeroVersioni() {
        return 1 + alternative.size();
    }

    public boolean haAlternative() {
        return !alternative.isEmpty();
    }
}
