package it.sepel.ai.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;

public class TestAnalizzatoreDomandaAI {

    public static void main(String[] args) throws Exception {

        TassonomiaSepelAI tassonomia = TestFactoryAI.caricaTassonomia();
        AnalizzatoreDomandaAI analizzatore = new AnalizzatoreDomandaAI("gpt-4o", tassonomia);

        ObjectMapper mapper = new ObjectMapper();
        List<String> domande = List.of(
                "Attribuzione del cognome materno ai figli",
                "Quali sono i requisiti per il riconoscimento della cittadinanza italiana per discendenza?",
                "Come si procede alla cancellazione anagrafica per irreperibilità?",
                "Quali sono le condizioni per l'affidamento familiare delle ceneri?",
                "In quali casi si procede alla cancellazione dalle liste elettorali per perdita del diritto di voto?",
                "Un cittadino straniero senza permesso di soggiorno può riconoscere il proprio figlio?",
                "Quale disciplina si applicava nel 2015 all'attribuzione del cognome materno ai figli?",
                "Un cittadino italiano residente all'estero ha avuto un figlio con una cittadina straniera. Come si procede alla trascrizione dell'atto di nascita e all'iscrizione AIRE del minore?"
        );
        int numero = 1;
        for (String domanda : domande) {
            System.out.println("\n========================================");
            System.out.println("TEST " + numero++);
            System.out.println("DOMANDA: " + domanda);
            long start = System.currentTimeMillis();
            try {
                AnalisiDomandaAI analisi = analizzatore.analizza(domanda);
                long tempo = System.currentTimeMillis() - start;
                System.out.println(mapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(analisi));
                System.out.println("TEMPO ANALISI: " + tempo + " ms");
            } catch (Exception e) {
                System.out.println("ERRORE: " + e.getMessage());
                e.printStackTrace(System.out);
            }
        }
    }
}
