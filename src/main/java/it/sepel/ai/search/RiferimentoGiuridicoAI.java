package it.sepel.ai.search;

public record RiferimentoGiuridicoAI(
        String riferimentoOriginale,
        String tipoContenuto,
        Integer idNaturaAtto,
        Integer idOrgano,
        String autorita,
        String numeroAtto,
        Integer annoAtto,
        String dataAtto,
        String protocollo,
        String articolo,
        OrigineRiferimentoAI origine) {

}
