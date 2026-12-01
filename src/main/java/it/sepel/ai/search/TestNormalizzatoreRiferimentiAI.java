package it.sepel.ai.search;

public class TestNormalizzatoreRiferimentiAI {

    public static void main(String[] args) {
        String[] numeri = {
            "91",
            "396",
            "n. 18644",
            "08083/2012",
            "28/99",
            "C 34/09",
            "C-333/13",
            "C-1/2005",
            "K.28.1",
            "k.60.1",
            "75/E",
            "07/E",
            "PG/2015/0891068",
            "CXXXI",
            " 28/2012",
            "0014489 ",
            "C?550/16",
            "7098R",
            "22/02/2017",
            "",
            null
        };
        System.out.println("========== NORMALIZZAZIONE NUMERI ==========");
        for (String numero : numeri) {
            System.out.printf("%-25s -> %s%n",
                    numero,
                    NormalizzatoreRiferimentiAI.normalizzaNumeroAtto(numero));
        }
        System.out.println("\n========== NORMALIZZAZIONE PROTOCOLLI ==========");
        for (String protocollo : new String[]{
            "0014489 ",
            "K.28.1",
            "prot. 0014489",
            "PG/2015/0891068",
            "005/0004898",
            "",
            null
        }) {
            System.out.printf("%-25s -> %s%n",
                    protocollo,
                    NormalizzatoreRiferimentiAI.normalizzaProtocollo(protocollo));
        }
        System.out.println("\n========== ALIAS ==========");
        stampaAlias("08083/2012", 2012, "GIURISPRUDENZA");
        stampaAlias("00091", 1992, "NORMATIVA");
        stampaAlias("0014489", 2022, "PRASSI");
        stampaAlias("5482/2003", 2004, "GIURISPRUDENZA");
        stampaAlias("C-333/13", 2014, "GIURISPRUDENZA");
        stampaAlias("75/E", 2005, "PRASSI");
        stampaAlias("28/99", 1999, "GIURISPRUDENZA");
    }

    private static void stampaAlias(String numero, Integer anno, String tipo) {
        System.out.println(numero + " | " + anno + " | " + tipo
                + " -> " + NormalizzatoreRiferimentiAI.generaAliasNumeroAtto(numero, anno, tipo));
    }
}
