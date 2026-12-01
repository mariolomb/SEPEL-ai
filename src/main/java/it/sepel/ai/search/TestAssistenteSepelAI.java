
package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.embedding.EmbeddingRequest;
import it.sepel.ai.indexing.ConfigurazioneChunking;
import it.sepel.ai.indexing.TokenizerAI;
import java.time.Duration;
import java.util.List;
import java.util.Scanner;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestAssistenteSepelAI {

    private static final String MODELLO_ANALISI = "gpt-5.4";
    private static final String MODELLO_RERANKING = "gpt-4o";
    private static final String MODELLO_RISPOSTA = "gpt-4o";
    
    
    

    private static final boolean SELEZIONE_ALGORITMICA = true;

    public static void main(String[] args) throws Exception {
        System.out.println("========== INIZIALIZZAZIONE SEPEL AI ==========");
        TassonomiaSepelAI tassonomia = TestFactoryAI.caricaTassonomia();
        TokenizerAI tokenizer = new TokenizerAI();
        String apiKey = System.getProperty("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getenv("OPENAI_API_KEY");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OPENAI_API_KEY non valorizzata");
        }
        OpenAiService service = new OpenAiService(apiKey, Duration.ofSeconds(120));
        GeneratoreEmbeddingDomandaAI generatoreEmbedding = testo -> {
            EmbeddingRequest request = EmbeddingRequest.builder()
                    .model(ConfigurazioneChunking.MODELLO_EMBEDDING)
                    .input(List.of(testo))
                    .build();
            List<Float> embedding = service.createEmbeddings(request)
                    .getData().get(0).getEmbedding().stream()
                    .map(Double::floatValue).toList();
            if (embedding.size() != ConfigurazioneChunking.DIMENSIONI_EMBEDDING
                    || embedding.stream().anyMatch(v -> !Float.isFinite(v))
                    || embedding.stream().allMatch(v -> v == 0.0f)) {
                throw new IllegalStateException("Embedding domanda non valido");
            }
            return embedding;
        };
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper()); Scanner scanner = new Scanner(System.in)) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            AnalizzatoreDomandaAI analizzatore = new AnalizzatoreDomandaAI(
                    MODELLO_ANALISI, tassonomia);
            CoordinatoreRicercaAI coordinatore = new CoordinatoreRicercaAI(
                    analizzatore,
                    generatoreEmbedding,
                    new MotoreRicercaAI(client),
                    new RicercaRiferimentiAI(client),
                    new RicercaArticoliAI(client),
                    new CaricatoreMetadatiAI(client),
                    new DeduplicatoreFontiAI());
            CaricatoreDocumentiAI caricatore = new CaricatoreDocumentiAI(client);
            GeneratoreRispostaAI generatoreRisposta = new GeneratoreRispostaAI(MODELLO_RISPOSTA);
            AssistenteSepelAI assistenteA = new AssistenteSepelAI(
                    coordinatore,
                    new RerankerAI(MODELLO_RERANKING),
                    new CostruttoreContestoAI(caricatore, tokenizer),
                    generatoreRisposta);
            AssistenteSepelAI assistenteB = new AssistenteSepelAI(
                    coordinatore,
                    new SelettoreAlgoritmicoAI(),
                    new CostruttoreContestoBilanciatoAI(caricatore, tokenizer),
                    generatoreRisposta);
            AssistenteSepelAI assistente = assistenteB;
            String strategia = "B - SELEZIONE ALGORITMICA";
            System.out.println("========== SEPEL AI INIZIALIZZATO ==========");
            System.out.println("MODELLO ANALISI: " + MODELLO_ANALISI);
            System.out.println("MODELLO RERANKING: " + MODELLO_RERANKING);
            System.out.println("MODELLO RISPOSTA: " + MODELLO_RISPOSTA);
            System.out.println("STRATEGIA PREDEFINITA: " + strategia);
            while (true) {
                System.out.println("\n============================================================");
                System.out.println("STRATEGIA ATTIVA: " + strategia);
                System.out.println("A    - Reranking LLM");
                System.out.println("B    - Selezione algoritmica");
                System.out.println("EXIT - Termina");
                System.out.println("Inserire una domanda oppure un comando:");
                System.out.println("============================================================");
                System.out.flush();
                if (!scanner.hasNextLine()) {
                    break;
                }
                String domanda = scanner.nextLine().trim();
                if ("EXIT".equalsIgnoreCase(domanda)) {
                    break;
                }
                if ("A".equalsIgnoreCase(domanda)) {
                    assistente = assistenteA;
                    strategia = "A - RERANKING LLM";
                    System.out.println("STRATEGIA ATTIVATA: " + strategia);
                    continue;
                }
                if ("B".equalsIgnoreCase(domanda)) {
                    assistente = assistenteB;
                    strategia = "B - SELEZIONE ALGORITMICA";
                    System.out.println("STRATEGIA ATTIVATA: " + strategia);
                    continue;
                }
                if (domanda.isBlank()) {
                    continue;
                }
                try {
                    System.out.println("\n========== ELABORAZIONE DOMANDA ==========");
                    System.out.println("STRATEGIA: " + strategia);
                    System.out.println("DOMANDA: " + domanda);
                    RispostaAssistenteAI risultato = assistente.rispondi(domanda);
                    stampaRisultato(risultato);
                    verificaRisultato(risultato);
                } catch (Exception e) {
                    System.err.println("ERRORE ELABORAZIONE DOMANDA: " + e.getMessage());
                    e.printStackTrace();
                }
            }
        }
        System.out.println("========== SESSIONE TERMINATA ==========");
    }

    private static void stampaRisultato(RispostaAssistenteAI r) {
        stampaAnalisi(r.retrieval().analisi());
        stampaReranking(r.reranking());
        stampaContesto(r.contesto());
        stampaRisposta(r.risposta());
        stampaPrestazioni(r);
    }

    private static void stampaAnalisi(AnalisiDomandaAI a) {
        System.out.println("\n========== ANALISI DOMANDA ==========");
        System.out.println("ORIGINALE: " + a.domandaOriginale());
        System.out.println("SEMANTICA: " + a.domandaSemantica());
        System.out.println("TESTUALE: " + a.ricercaTestuale());
        System.out.println("FATTISPECIE: " + a.fattispecie());
        System.out.println("CLASSIFICAZIONI: " + a.classificazioni());
        System.out.println("DISCIPLINA ATTUALE: " + a.disciplinaAttuale());
        System.out.println("DATA RIFERIMENTO: " + a.dataRiferimento());
        System.out.println("ANNO RIFERIMENTO: " + a.annoRiferimento());
        System.out.println("PERIODO RIFERIMENTO: " + a.periodoRiferimento());
        System.out.println("SOTTODOMANDE: " + a.sottodomande());
        System.out.println("TIPO RICHIESTA: " + a.tipoRichiesta());
        System.out.println("RIFERIMENTI GIURIDICI:");
        for (RiferimentoGiuridicoAI riferimento : a.riferimentiGiuridici()) {
            System.out.println(riferimento);
        }
    }

    private static void stampaReranking(RisultatoRerankingAI r) {
        System.out.println("\n========== RERANKING ==========");
        System.out.println("CANDIDATI ESAMINATI: " + r.numeroCandidatiEsaminati());
        System.out.println("FONTI SELEZIONATE: " + r.fonti().size());
        int posizione = 1;
        for (FonteSelezionataAI fonte : r.fonti()) {
            CandidatoRicercaAI candidato = fonte.candidato();
            System.out.printf("%02d | %03d | %s | %s | %s | %s%n",
                    posizione++,
                    fonte.pertinenza(),
                    fonte.ruolo(),
                    candidato.getIdDocumento(),
                    candidato.getDocumento().getData(),
                    candidato.getDocumento().getTitolo());
            System.out.println("     MOTIVAZIONE: " + fonte.motivazione());
            System.out.println("     RIFERIMENTO ESPLICITO VERIFICATO: "
                    + fonte.riferimentoEsplicitoVerificato());
        }
    }

    private static void stampaContesto(ContestoRispostaAI c) {
        System.out.println("\n========== CONTESTO DOCUMENTALE ==========");
        System.out.println("FONTI INCLUSE: " + c.fonti().size());
        System.out.println("FONTI ESCLUSE: " + c.fontiEscluse());
        System.out.println("TOKEN CONTESTO: " + c.numeroToken());
        for (FonteContestoAI fonte : c.fonti()) {
            System.out.printf("[%s] | %s | %s | TOKEN %d | %s%n",
                    fonte.codice(),
                    fonte.idDocumento(),
                    fonte.modalitaRecupero(),
                    fonte.numeroToken(),
                    fonte.titolo());
        }
        if (!c.avvertenze().isEmpty()) {
            System.out.println("\nAVVERTENZE:");
            for (String avvertenza : c.avvertenze()) {
                System.out.println(avvertenza);
            }
        }
    }

    private static void stampaRisposta(RispostaGenerataAI r) {
        System.out.println("\n============================================================");
        System.out.println("                    RISPOSTA SEPEL AI");
        System.out.println("============================================================\n");
        System.out.println(r.testo());
        System.out.println("\n========== FONTI EFFETTIVAMENTE CITATE ==========");
        for (FonteContestoAI fonte : r.fontiCitate()) {
            System.out.printf("[%s] | %s | %s | %s%n",
                    fonte.codice(),
                    fonte.idDocumento(),
                    fonte.data(),
                    fonte.titolo());
        }
        System.out.println("\nCITAZIONI NON VALIDE: " + r.citazioniNonValide());
    }

    private static void stampaPrestazioni(RispostaAssistenteAI r) {
        RisultatoRetrievalAI retrieval = r.retrieval();
        RisultatoRerankingAI reranking = r.reranking();
        ContestoRispostaAI contesto = r.contesto();
        RispostaGenerataAI risposta = r.risposta();
        System.out.println("\n========== PRESTAZIONI COMPLESSIVE ==========");
        System.out.printf("%-40s %8d ms%n",
                "Analisi domanda", retrieval.tempoAnalisi());
        System.out.printf("%-40s %8d ms%n",
                "Embedding domanda", retrieval.tempoEmbedding());
        System.out.printf("%-40s %8d ms%n",
                "Ricerca ibrida", retrieval.tempoRicercaIbrida());
        System.out.printf("%-40s %8d ms%n",
                "Ricerca riferimenti", retrieval.tempoRiferimenti());
        System.out.printf("%-40s %8d ms%n",
                "Caricamento metadati", retrieval.tempoMetadati());
        System.out.printf("%-40s %8d ms%n",
                "Deduplicazione", retrieval.tempoDeduplicazione());
        System.out.printf("%-40s %8d ms%n",
                "Retrieval complessivo", retrieval.tempoComplessivo());
        System.out.printf("%-40s %8d ms%n",
                "Reranking", reranking.tempoReranking());
        System.out.printf("%-40s %8d ms%n",
                "Costruzione contesto", contesto.tempoCostruzione());
        System.out.printf("%-40s %8d ms%n",
                "Generazione risposta", risposta.tempoGenerazione());
        System.out.printf("%-40s %8d ms%n",
                "TEMPO TOTALE", r.tempoComplessivo());
        System.out.println("\n========== CONSUMO TOKEN ==========");
        System.out.println("RERANKING INPUT: " + reranking.tokenInput());
        System.out.println("RERANKING OUTPUT: " + reranking.tokenOutput());
        System.out.println("GENERAZIONE INPUT: " + risposta.tokenInput());
        System.out.println("GENERAZIONE OUTPUT: " + risposta.tokenOutput());
        System.out.println("SUBTOTALE INPUT: "
                + (reranking.tokenInput() + risposta.tokenInput()));
        System.out.println("SUBTOTALE OUTPUT: "
                + (reranking.tokenOutput() + risposta.tokenOutput()));
        System.out.println("\n========== EFFICACIA SELEZIONE ==========");
        System.out.println("CANDIDATI INIZIALI: "
                + retrieval.candidatiPrimaDeduplicazione());
        System.out.println("CANDIDATI DEDUPLICATI: "
                + retrieval.candidati().size());
        System.out.println("FONTI SELEZIONATE: " + reranking.fonti().size());
        System.out.println("FONTI NEL CONTESTO: " + contesto.fonti().size());
        System.out.println("FONTI CITATE: " + risposta.fontiCitate().size());
    }

    private static void verificaRisultato(RispostaAssistenteAI r) {
        System.out.println("\n========== VERIFICA INTEGRITA ==========");
        boolean rispostaValida = r.risposta().testo() != null
                && !r.risposta().testo().isBlank();
        boolean contestoValido = r.contesto().numeroToken() <= 60000;
        boolean citazioniValide = r.risposta().citazioniNonValide().isEmpty();
        boolean fontiCoerenti = r.risposta().fontiCitate().stream()
                .allMatch(f -> r.contesto().fonti().contains(f));
        verifica("Risposta non vuota", rispostaValida);
        verifica("Rispetto budget contesto", contestoValido);
        verifica("Citazioni formalmente valide", citazioniValide);
        verifica("Coerenza fonti citate", fontiCoerenti);
        if (r.risposta().fontiCitate().isEmpty()) {
            System.out.println("ATTENZIONE: RISPOSTA PRIVA DI CITAZIONI");
        }
        System.out.println("ESITO CONTROLLI AUTOMATICI: "
                + (rispostaValida && contestoValido
                && citazioniValide && fontiCoerenti
                        ? "SUPERATO" : "FALLITO"));
    }

    private static void verifica(String descrizione, boolean esito) {
        System.out.println("TEST [" + descrizione + "]: "
                + (esito ? "SUPERATO" : "FALLITO"));
    }
}
