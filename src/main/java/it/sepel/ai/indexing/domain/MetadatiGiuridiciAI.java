package it.sepel.ai.indexing.domain;

public record MetadatiGiuridiciAI(
        String idDocumento,
        Integer idContenuto,
        String tipoContenuto,
        String titolo,
        Integer idNaturaAtto,
        String naturaAtto,
        String numeroAtto,
        String dataAtto,
        Integer annoAtto,
        Integer idOrgano,
        String organo,
        Integer idRegione,
        String protocollo,
        String numeroGU,
        String dataGU) {

}
