package it.sepel.ai.search;
import java.util.Map;
import java.util.Set;
public final class TassonomiaAttiAI {
    private static final Map<String, Set<Integer>> NATURE = Map.of(
            "NORMATIVA", Set.of(1,2,3,4,5,6,7,8,9,10,11,12,13,14),
            "GIURISPRUDENZA", Set.of(1,2,3),
            "PRASSI", Set.of(1,2,3,4,5));
    private static final Set<Integer> ORGANI = Set.of(98728,98731,98740,98742,98750,98773,98775,98783,98803,98855,98877,99038,99129,99139,99177,99185,99292,106701,108292,108291,108290,108293,108294);
    public static final String PROMPT = """
        NORMATIVA: 1 Codice Civile; 2 Codice Penale; 3 Costituzione; 4 Decreto Legge; 5 Decreto Legislativo; 6 Decreto Ministeriale; 7 D.P.C.M.; 8 D.P.R.; 9 Legge; 10 Regio Decreto; 11 Altro; 12 Convenzione; 13 Trattato; 14 Accordo Internazionale.
        GIURISPRUDENZA: 1 Sentenza; 2 Ordinanza; 3 Altro.
        PRASSI: 1 Circolare; 2 Direttiva; 3 Nota; 4 Ordinanza; 5 Altro.
        ORGANI GIUDICANTI:
        98728 Consiglio di Stato; 98731 TAR Friuli Venezia Giulia; 98740 TAR Sardegna; 98742 TAR Lazio; 98750 Corte Costituzionale; 98773 Consiglio Giustizia Amministrativa Regione Sicilia; 98775 TAR Lombardia; 98783 Corte di Cassazione Civile; 98803 Corte di Cassazione; 98855 Tribunale; 98877 TAR Piemonte; 99038 TAR; 99129 Tribunale Civile; 99139 Corte di Cassazione Penale; 99177 Commissione di Giustizia Corte Europea; 99185 Corte d'Appello; 99292 Tribunale Regionale Giustizia Amministrativa; 106701 Corte di Giustizia Europea Comunita' Europea; 108292 Pretura di Genova; 108291 Corte dei Conti; 108290 Tribunale Minori; 108293 Commissione Tributaria Regionale; 108294 Giudice di Pace.
        """;
    private TassonomiaAttiAI() {
    }
    public static boolean valida(RiferimentoGiuridicoAI r) {
        if (r == null || r.tipoContenuto() == null) {
            return false;
        }
        Set<Integer> nature = NATURE.get(r.tipoContenuto());
        return nature != null && (r.idNaturaAtto() == null || nature.contains(r.idNaturaAtto()))
                && (r.idOrgano() == null || ("GIURISPRUDENZA".equals(r.tipoContenuto()) && ORGANI.contains(r.idOrgano())));
    }
}
