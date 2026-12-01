package it.sepel.ai.search;
import java.util.List;
public record AnalisiDomandaAI(
        String domandaOriginale,
        String domandaSemantica,
        String ricercaTestuale,
        String fattispecie,
        List<String> sinonimi,
        List<String> fattispecieDistinte,
        List<String> riferimentiNormativi,
        List<String> riferimentiGiurisprudenziali,
        List<ClassificazioneDomandaAI> classificazioni,
        boolean disciplinaAttuale,
        String dataRiferimento,
        Integer annoRiferimento,
        String periodoRiferimento,
        List<String> sottodomande,
        List<RiferimentoGiuridicoAI> riferimentiGiuridici,
        TipoRichiestaAI tipoRichiesta) {
}