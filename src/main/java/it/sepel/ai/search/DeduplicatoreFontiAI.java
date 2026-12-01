package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DeduplicatoreFontiAI {

    public List<GruppoFontiAI> raggruppa(List<DocumentoAI> documenti) {
        if (documenti == null || documenti.isEmpty()) {
            return List.of();
        }
        Map<String, DocumentoAI> documentiUnici = new LinkedHashMap<>();
        for (DocumentoAI documento : documenti) {
            if (documento == null || documento.getIdDocumento() == null) {
                throw new IllegalArgumentException("Documento non valido");
            }
            documentiUnici.putIfAbsent(documento.getIdDocumento(), documento);
        }
        Map<String, List<DocumentoAI>> gruppi = new LinkedHashMap<>();
        for (DocumentoAI documento : documentiUnici.values()) {
            String chiave = IdentitaGiuridicaAI.generaChiave(documento);
            gruppi.computeIfAbsent(chiave, k -> new ArrayList<>())
                    .add(documento);
        }
        List<GruppoFontiAI> risultati = new ArrayList<>();
        for (Map.Entry<String, List<DocumentoAI>> entry : gruppi.entrySet()) {
            List<DocumentoAI> versioni = entry.getValue();
            DocumentoAI principale = versioni.get(0);
            List<DocumentoAI> alternative = versioni.subList(1, versioni.size());
            risultati.add(new GruppoFontiAI(
                    entry.getKey(),
                    principale,
                    List.copyOf(alternative)));
        }
        return List.copyOf(risultati);
    }
}
