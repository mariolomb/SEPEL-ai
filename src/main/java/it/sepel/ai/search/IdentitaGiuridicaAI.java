package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.Set;

public final class IdentitaGiuridicaAI {

    private static final Set<Integer> ORGANI_AMMESSI = Set.of(
            98750, 98728, 98783, 98803, 99139);

    private IdentitaGiuridicaAI() {
    }

    public static String generaChiave(DocumentoAI documento) {
        if (documento == null || documento.getIdDocumento() == null) {
            throw new IllegalArgumentException("Documento non valido");
        }
        if ("GIURISPRUDENZA".equals(documento.getTipoContenuto())) {
            String chiave = generaChiaveGiurisprudenza(documento);
            if (chiave != null) {
                return chiave;
            }
        }
        return "DOCUMENTO:" + documento.getIdDocumento();
    }

    private static String generaChiaveGiurisprudenza(DocumentoAI d) {
        if (d.getIdOrgano() == null
                || !ORGANI_AMMESSI.contains(d.getIdOrgano())
                || d.getIdNaturaAtto() == null
                || !numeroValido(d.getNumeroAttoNormalizzato())
                || !dataValida(d.getData())) {
            return null;
        }
        return "GIURISPRUDENZA:"
                + d.getIdOrgano() + ":"
                + d.getIdNaturaAtto() + ":"
                + d.getData() + ":"
                + normalizzaNumero(d.getNumeroAttoNormalizzato());
    }

    private static boolean numeroValido(String numero) {
        return numero != null && numero.matches("[0-9]+");
    }

    private static boolean dataValida(String data) {
        return data != null && !data.isBlank();
    }

    private static String normalizzaNumero(String numero) {
        return numero.replaceFirst("^0+(?!$)", "");
    }
}
