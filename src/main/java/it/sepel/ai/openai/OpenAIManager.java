package it.sepel.ai.openai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.Usage;
import com.theokanning.openai.completion.chat.ChatCompletionRequest;
import com.theokanning.openai.completion.chat.ChatCompletionResult;
import com.theokanning.openai.completion.chat.ChatMessage;
import com.theokanning.openai.embedding.Embedding;
import com.theokanning.openai.embedding.EmbeddingRequest;
import it.sepel.ai.domain.AIResponse;
import it.sepel.ai.domain.Contenuto;
import it.sepel.ai.domain.QueryAnalysis;
import it.sepel.ai.domain.TutorChatMessage;
import it.sepel.ai.domain.TutorChatSession;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Service;
import retrofit2.HttpException;

@Service
@DependsOn("loadAppConfig")
public class OpenAIManager {

    //private final static String API_KEY = "";
    //private final static String OPEN_AI_MODEL = "gpt-4-turbo";
    private final static String OPEN_AI_MODEL_4O = "gpt-4o";
    private final static String OPEN_AI_MODEL_4O_MINI = "gpt-4o-mini";

    //obsoleto da eliminare
    //private final static String OPEN_AI_EMBEDDING_MODEL = "text-embedding-ada-002";
    //aggiornato a
    private static final String OPEN_AI_EMBEDDING_MODEL = "text-embedding-3-small";

    private static final Logger log = LoggerFactory.getLogger(OpenAIManager.class);

    private OpenAiService openAiService;

    private OpenAiService getOpenAiService() {
        if (this.openAiService == null) {
            String API_KEY = System.getProperty("OPENAI_API_KEY");
            if (StringUtils.isEmpty(API_KEY)) {
                throw new IllegalStateException("OPENAI_API_KEY non è valorizzata");
            }
            this.openAiService = new OpenAiService(API_KEY, Duration.ofSeconds(120));
        } else {
            //log.info("OpenAiService is initialized");
        }
        return this.openAiService;
    }

    private String getContenutiRilevanti(List<Contenuto> cc) throws Exception {
        StringBuilder contenutiRilevanti = new StringBuilder();
        Integer numToken = 0;
        int posizione = 0;
        log.info("========== DOCUMENTI PER OPENAI ==========");
        log.info("Documenti disponibili: {}", cc.size());
        for (Contenuto c : cc) {
            String testo = c.getTesto();
            log.info("ID: {} | Caratteri testo: {}", c.getIdContenuto(), testo == null ? -1 : testo.length());
            Integer numTokenTesto = getRquestNumToken(testo);
            if (numToken + numTokenTesto > 60000) {
                log.info("Limite token raggiunto. Documento escluso: {}", c.getTitolo());
                break;
            }
            contenutiRilevanti.append(testo);
            numToken = numToken + numTokenTesto;
            log.info("{} | ID: {} | Tipo: {} | Score: {} | Token: {} | Token cumulativi: {} | Titolo: {}",
                    ++posizione, c.getIdContenuto(), c.getTipoContenuto(),
                    c.getScore(), numTokenTesto, numToken, c.getTitolo());
        }
        log.info("Documenti inclusi: {} su {}", posizione, cc.size());
        log.info("Caratteri complessivi: {}", contenutiRilevanti.length());
        log.info("Token documenti: {}", numToken);
        log.info("=========================================");
        return contenutiRilevanti.toString();
    }

    public AIResponse processQuery(String userQuery, List<TutorChatMessage> history, List<Contenuto> cc) throws Exception {
        String OPEN_AI_MODEL = OPEN_AI_MODEL_4O;
        String contenutiRilevanti = getContenutiRilevanti(cc);
        Integer numToken = getRquestNumToken(contenutiRilevanti);
        log.info("========== GENERAZIONE RISPOSTA ==========");
        log.info("Domanda utente [{}]", userQuery);
        log.info("Messaggi precedenti [{}]", history.size());
        log.info("Documenti disponibili [{}]", cc.size());
        log.info("Token documentali [{}]", numToken);
        log.info("Sto usando il modello [{}]", OPEN_AI_MODEL);
        List<ChatMessage> cmm = new ArrayList<>();
        cmm.add(new ChatMessage("system", """
            Sei un assistente specializzato nei servizi demografici comunali italiani.
            Rispondi alle domande degli abbonati al portale Lo Stato Civile Italiano.
            Utilizza prioritariamente i documenti forniti.
            Considera il contesto della conversazione precedente.
            Interpreta i riferimenti impliciti alle domande e alle risposte precedenti.
            Fornisci risposte chiare, precise e operative.
            Fai riferimento ai documenti senza utilizzare la frase "Secondo i documenti forniti".
            """));
        for (TutorChatMessage m : history) {
            String role = "user".equals(m.getRole()) ? "user" : "assistant";
            cmm.add(new ChatMessage(role, m.getText()));
        }
        if (!contenutiRilevanti.isBlank()) {
            cmm.add(new ChatMessage("user", "Documenti di riferimento per la risposta:\n" + contenutiRilevanti));
        }
        cmm.add(new ChatMessage("user", userQuery));
        ChatCompletionRequest request = ChatCompletionRequest.builder()
                .model(OPEN_AI_MODEL)
                .messages(cmm)
                .maxTokens(2000)
                .temperature(0.2)
                .build();
        ChatCompletionResult result = getOpenAiService().createChatCompletion(request);
        String assistantResponse = result.getChoices().get(0).getMessage().getContent();
        Usage u = result.getUsage();
        AIResponse ret = new AIResponse();
        ret.setResponse(assistantResponse);
        ret.setPromptTokens(u.getPromptTokens());
        ret.setCompletionTokens(u.getCompletionTokens());
        ret.setTotalTokens(u.getTotalTokens());
        ret.setId(result.getId());
        log.info("Token prompt effettivi [{}]", u.getPromptTokens());
        log.info("Token risposta [{}]", u.getCompletionTokens());
        log.info("Token complessivi API [{}]", u.getTotalTokens());
        log.info("==========================================");
        return ret;
    }

    public AIResponse processQuery(TutorChatSession s, String lastUserQuery) throws Exception {
        String OPEN_AI_MODEL = OPEN_AI_MODEL_4O;
        TutorChatMessage lastMessage = s.getLastUserMessage();
        String contenutiRilevanti = "";

        List<ChatMessage> cmm = new ArrayList();
        cmm.add(new ChatMessage("system", "Sei un assistente che risponde alle domande che ti pongono gli abbonati"
                + "al portale Lo stato civile Italiano. Usa prima di tutto i documenti forniti per rispondere alle domande e fai riferimento"
                + "ad essi nelle risposte senza utilizzare la frase Secondo i documenti forniti"));

        //se è un chiarimento mando tutta la lista dei messaggi con relativi contenuti
        for (TutorChatMessage m : s.getMessages()) {
            ChatMessage cm = new ChatMessage(m.getRole(), m.getText());
            cmm.add(cm);

            //prendo gli ultimi contenuti
            if (!m.getAttachments().isEmpty()) {
                contenutiRilevanti = contenutiRilevanti + getContenutiRilevanti(m.getAttachments());
            }
        }

        //calcola numero dei token
        Integer numToken = getRquestNumToken(contenutiRilevanti);
        log.info("Num token totali richiesta [" + numToken + "]");

        /*
        if (numToken > 28000) {
            OPEN_AI_MODEL = OPEN_AI_MODEL_4O_MINI;
        }
         */
        log.info("Sto usando il modello [" + OPEN_AI_MODEL + "]");
        cmm.add(new ChatMessage("user", "La domanda precedente è : " + lastMessage.getText()));
        cmm.add(new ChatMessage("user", "Ecco i documenti rilevanti: " + contenutiRilevanti));
        cmm.add(new ChatMessage("user", "Ora rispondi a questa domanda considerando il fatto che è un chiarimento rispetto alla"
                + "domanda precedente: " + lastUserQuery));
        ChatCompletionRequest request = ChatCompletionRequest.builder()
                .model(OPEN_AI_MODEL)
                .messages(cmm)
                .maxTokens(1000)
                .temperature(0.2)
                .build();
        ChatCompletionResult result = getOpenAiService().createChatCompletion(request);
        String assistantResponse = result.getChoices().get(0).getMessage().getContent();
        Usage u = result.getUsage();
        AIResponse ret = new AIResponse();
        ret.setResponse(assistantResponse);
        ret.setPromptTokens(u.getPromptTokens());
        ret.setCompletionTokens(u.getCompletionTokens());
        ret.setTotalTokens(u.getTotalTokens());
        ret.setId(result.getId());
        return ret;
    }

    public AIResponse processQuery(String userQuery, List<Contenuto> cc) throws Exception {

        String OPEN_AI_MODEL = OPEN_AI_MODEL_4O;
        String contenutiRilevanti = getContenutiRilevanti(cc);
        Integer numToken = getRquestNumToken(contenutiRilevanti);
        log.info("Num token totali richiesta [" + numToken + "]");

        /*
        if (numToken > 28000) {
            OPEN_AI_MODEL = OPEN_AI_MODEL_4O_MINI;
        }
         */
        log.info("Sto usando il modello [" + OPEN_AI_MODEL + "]");
        ChatMessage m = new ChatMessage();
        ChatCompletionRequest request = ChatCompletionRequest.builder()
                .model(OPEN_AI_MODEL)
                .messages(List.of(
                        new ChatMessage("system", "Sei un assistente che risponde alle domande che ti pongono gli abbonati"
                                + "al portale Lo stato civile Italiano. Usa prima di tutto i documenti forniti per rispondere alle domande e fai riferimento"
                                + "ad essi nelle risposte senza utilizzare la frase Secondo i documenti forniti"),
                        new ChatMessage("user", "Ecco i documenti rilevanti: " + contenutiRilevanti),
                        new ChatMessage("user", "Ora rispondi a questa domanda: " + userQuery)
                ))
                .maxTokens(1000)
                .temperature(0.2)
                .build();
        ChatCompletionResult result = getOpenAiService().createChatCompletion(request);
        String assistantResponse = result.getChoices().get(0).getMessage().getContent();
        Usage u = result.getUsage();
        AIResponse ret = new AIResponse();
        ret.setResponse(assistantResponse);
        ret.setPromptTokens(u.getPromptTokens());
        ret.setCompletionTokens(u.getCompletionTokens());
        ret.setTotalTokens(u.getTotalTokens());
        ret.setId(result.getId());
        return ret;
    }

    public List<Double> generateEmbedding(String text) throws Exception {
        if (StringUtils.isEmpty(text)) {
            throw new Exception("Il testo per embedding non può essere vuoto");
        }
        EmbeddingRequest request = EmbeddingRequest.builder()
                .model(OPEN_AI_EMBEDDING_MODEL)
                .input(List.of(text))
                .build();
        try {
            List<Embedding> embeddings = getOpenAiService().createEmbeddings(request).getData();
            List<Double> embeddingVector = embeddings.get(0).getEmbedding();
            log.info("Embedding generato by openAI");
            return embeddingVector;
        } catch (HttpException e) {
            String errorBody = e.response() != null && e.response().errorBody() != null
                    ? e.response().errorBody().string()
                    : "no error body";
            log.error("OpenAI 400 error: {}", errorBody);
            throw new RuntimeException("Errore OpenAI: " + errorBody, e);
        }
    }

    public QueryAnalysis analyzeQuery(TutorChatSession session, String userQuery) {
        QueryAnalysis fallback = new QueryAnalysis();
        fallback.setType(QueryAnalysis.Type.NEW_QUESTION);
        fallback.setSearchQuery(userQuery);
        try {
            StringBuilder history = new StringBuilder();
            List<TutorChatMessage> messages = session.getContextMessages();
            int start = Math.max(0, messages.size() - 10);
            for (int i = start; i < messages.size(); i++) {
                TutorChatMessage m = messages.get(i);
                String role = "user".equals(m.getRole()) ? "UTENTE" : "ASSISTENTE";
                history.append(role).append(": ").append(m.getText()).append("\n");
            }
            String systemPrompt = """
                Sei il componente di analisi delle domande di un assistente specializzato
                nei servizi demografici comunali italiani: anagrafe, stato civile,
                cittadinanza, elettorale, polizia mortuaria, documenti di identità
                e documentazione amministrativa.
                Devi analizzare l'ultima domanda dell'utente considerando la conversazione precedente.
                Non devi rispondere alla domanda.
                Devi stabilire se sia necessario acquisire nuove informazioni documentali
                oppure utilizzare esclusivamente le informazioni già disponibili nella conversazione.
                Devi classificare la richiesta in una delle seguenti categorie:
                NEW_QUESTION:
                La domanda introduce una questione indipendente dalla conversazione precedente.
                FOLLOW_UP:
                La domanda riguarda l'argomento precedente e introduce nuovi fatti,
                nuove condizioni, eccezioni, questioni giuridiche o richieste di informazioni
                non ancora fornite, che possono richiedere una nuova ricerca documentale.
                Rientrano in questa categoria anche le richieste di approfondimento normativo,
                di verifica della correttezza giuridica e di produzione di nuovi atti
                amministrativi che richiedono ulteriori informazioni.
                CLARIFICATION:
                La domanda richiede una spiegazione, una sintesi, una semplificazione,
                una riscrittura, una modifica stilistica o una diversa organizzazione
                delle informazioni già fornite, senza introdurre nuove questioni giuridiche.
                Le richieste di riscrittura di un documento già prodotto devono essere
                classificate come CLARIFICATION, anche quando riguardano documenti
                amministrativi o contengono riferimenti normativi.
                La richiesta di mantenere riferimenti normativi già presenti non costituisce
                una nuova questione giuridica e non richiede una nuova ricerca documentale.
                La richiesta di aggiungere riferimenti normativi non ancora forniti
                deve invece essere classificata come FOLLOW_UP.
                La presenza di termini giuridici o amministrativi nella domanda
                non implica necessariamente la necessità di una nuova ricerca.
                Valuta l'operazione effettivamente richiesta dall'utente.
                Se non esistono precedenti domande dell'utente, usa NEW_QUESTION.
                In caso di dubbio relativo alla necessità di acquisire nuove informazioni
                giuridiche, scegli FOLLOW_UP.
                In caso di semplice trasformazione del testo precedente, scegli CLARIFICATION.
                Esempi di classificazione:
                "Riscrivi il modello in forma più sintetica" -> CLARIFICATION
                "Riscrivi il modello mantenendo tutti i riferimenti normativi" -> CLARIFICATION
                "Mantieni tutti i riferimenti normativi già presenti" -> CLARIFICATION
                "Spiegamelo più semplicemente" -> CLARIFICATION
                "Fammi una sintesi" -> CLARIFICATION
                "Organizza la risposta in una tabella" -> CLARIFICATION
                "Rendi il documento più formale" -> CLARIFICATION
                "Riscrivi il provvedimento in forma schematica" -> CLARIFICATION
                "Aggiungi i riferimenti normativi mancanti" -> FOLLOW_UP
                "Verifica se i riferimenti normativi sono ancora vigenti" -> FOLLOW_UP
                "Quali sono le eccezioni?" -> FOLLOW_UP
                "E se il cittadino fosse straniero?" -> FOLLOW_UP
                "Quali sono i termini del procedimento?" -> FOLLOW_UP
                "Prepara un modello di provvedimento" -> FOLLOW_UP
                Per NEW_QUESTION e FOLLOW_UP produci una searchQuery autonoma,
                completa e comprensibile senza conoscere la conversazione.
                Mantieni tutti gli elementi giuridicamente rilevanti della fattispecie.
                Risolvi riferimenti impliciti, pronomi e riferimenti alle risposte precedenti.
                Elimina soltanto gli elementi linguistici non utili alla ricerca.
                Non introdurre fatti, norme o presupposti non presenti nella conversazione.
                Non considerare automaticamente corrette le precedenti risposte dell'assistente.
                Non suggerire una soluzione nella query.
                Per CLARIFICATION imposta sempre searchQuery a null.
                Restituisci esclusivamente un oggetto JSON valido nel formato:
                {
                    "type": "NEW_QUESTION",
                    "searchQuery": "testo della ricerca"
                }
                I soli valori ammessi per type sono NEW_QUESTION, FOLLOW_UP e CLARIFICATION.
                Non utilizzare Markdown.
                Non aggiungere spiegazioni o testo esterno all'oggetto JSON.
                """;
            ChatCompletionRequest request = ChatCompletionRequest.builder()
                    .model(OPEN_AI_MODEL_4O_MINI)
                    .messages(List.of(
                            new ChatMessage("system", systemPrompt),
                            new ChatMessage("user", "Conversazione precedente:\n" + history),
                            new ChatMessage("user", "Ultima domanda:\n" + userQuery)
                    ))
                    .maxTokens(500)
                    .temperature(0.0)
                    .build();
            ChatCompletionResult result = getOpenAiService().createChatCompletion(request);
            String output = result.getChoices().get(0).getMessage().getContent();
            log.info("Analisi domanda OpenAI [{}]", output);
            if (output == null || output.isBlank()) {
                return fallback;
            }
            output = output.trim()
                    .replaceFirst("^```(?:json)?\\s*", "")
                    .replaceFirst("\\s*```$", "");
            ObjectMapper mapper = new ObjectMapper();
            QueryAnalysis analysis = mapper.readValue(output, QueryAnalysis.class);
            if (analysis == null || analysis.getType() == null) {
                return fallback;
            }
            if (session.getLastUserMessage() == null) {
                analysis.setType(QueryAnalysis.Type.NEW_QUESTION);
            }
            if (analysis.getType() == QueryAnalysis.Type.CLARIFICATION) {
                analysis.setSearchQuery(null);
            } else if (analysis.getSearchQuery() == null || analysis.getSearchQuery().isBlank()) {
                analysis.setSearchQuery(userQuery);
            }
            log.info("========== ANALISI DOMANDA ==========");
            log.info("Domanda originale [{}]", userQuery);
            log.info("Classificazione [{}]", analysis.getType());
            log.info("Query Elasticsearch [{}]", analysis.getSearchQuery());
            log.info("=====================================");
            return analysis;
        } catch (Exception e) {
            log.warn("Errore analisi domanda. Utilizzo domanda originale.", e);
            return fallback;
        }
    }

    //metodo che torna il numero di token associati ad un testo usando un
    //programma python esterno
    public Integer getRquestNumToken(String inputText) throws Exception {

        if (inputText == null || inputText.isEmpty()) {
            return 0;
        }

        Path tempFile = Files.createTempFile("token_input", ".txt");

        try {
            Files.write(
                    tempFile,
                    inputText.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.WRITE
            );

            ProcessBuilder processBuilder = new ProcessBuilder(
                    "/opt/applicazioni/SEPEL-ai/.venv/bin/python",
                    "/opt/applicazioni/SEPEL-ai/count_tokens2.py",
                    tempFile.toString()
            );

            processBuilder.redirectErrorStream(true);

            Process process = processBuilder.start();

            String output;

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                            process.getInputStream(),
                            StandardCharsets.UTF_8))) {

                output = reader.lines()
                        .collect(Collectors.joining("\n"))
                        .trim();
            }

            int exitCode = process.waitFor();

            if (exitCode != 0) {
                log.error("Errore conteggio token. Exit code [{}], output [{}]",
                        exitCode, output);

                throw new IllegalStateException(
                        "Errore conteggio token: " + output);
            }

            if (!output.matches("\\d+")) {
                throw new IllegalStateException(
                        "Output non valido dal contatore token: " + output);
            }

            Integer numToken = Integer.valueOf(output);

            if (numToken == 0) {
                throw new IllegalStateException(
                        "Conteggio token nullo per un testo non vuoto");
            }

            log.info("Caratteri testo [{}] - Token [{}]",
                    inputText.length(), numToken);

            return numToken;

        } finally {
            Files.deleteIfExists(tempFile);
        }
    }
}
