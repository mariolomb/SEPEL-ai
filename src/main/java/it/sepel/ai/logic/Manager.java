package it.sepel.ai.logic;

import it.sepel.acl2sb.domain.LoginResult;
import it.sepel.ai.domain.AIResponse;
import it.sepel.ai.domain.Contenuto;
import it.sepel.ai.domain.TutorChatMessage;
import it.sepel.ai.domain.ELSearch;
import it.sepel.ai.domain.ItemCronologia;
import it.sepel.ai.domain.QueryAnalysis;
import it.sepel.ai.domain.Rating;
import it.sepel.ai.domain.TutorChatSession;
import it.sepel.ai.elasticsearch.ELManager;
import it.sepel.ai.mapper.ApplicationMapper;
import it.sepel.ai.openai.OpenAIManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.subject.Subject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class Manager {

    public static final String SYSTEM_ROLE = "system";
    public static final String USER_ROLE = "user";

    public static final Map<String, String> typeAllegatoMap = new HashMap();
    public static final Map<String, String> linkAllegatoMap = new HashMap();

    static {
        typeAllegatoMap.put("QUESITO", "Quesito");
        typeAllegatoMap.put("ARTICOLO_RIVISTA", "Articolo Rivista");
        typeAllegatoMap.put("ARTICOLO_FOCUS", "Articolo Focus");
        typeAllegatoMap.put("NORMATIVA", "Normativa");
        typeAllegatoMap.put("PRASSI", "Prassi");
        typeAllegatoMap.put("GIURISPRUDENZA", "Giurisprudenza");
        typeAllegatoMap.put("CORSO", "Corso");
        typeAllegatoMap.put("MODULO_GEMO", "Modulistica");
        typeAllegatoMap.put("VARIE", "Varie");
    }

    static {
        linkAllegatoMap.put("QUESITO", "https://www.sepel.it/viewQuesito?id=");
        linkAllegatoMap.put("ARTICOLO_RIVISTA", "https://www.sepel.it/viewArticoloRivista?id=");
        linkAllegatoMap.put("ARTICOLO_FOCUS", "https://www.sepel.it/viewArticoloFocus?id=");
        linkAllegatoMap.put("NORMATIVA", "https://www.sepel.it/viewNormativa?id=");
        linkAllegatoMap.put("PRASSI", "https://www.sepel.it/viewPrassi?id=");
        linkAllegatoMap.put("GIURISPRUDENZA", "https://www.sepel.it/viewGiurisprudenza?id=");
        linkAllegatoMap.put("CORSO", "https://www.sepel.it/viewCorso?id=");
        linkAllegatoMap.put("MODULO_GEMO", "https://www.sepel.it/viewModulistica?id=");
        linkAllegatoMap.put("VARIE", "https://www.sepel.it/file/");
    }

    @Autowired
    ELManager elManager;

    @Autowired
    OpenAIManager openAIManager;

    @Autowired
    ApplicationMapper mapper;

    private static final Logger log = LoggerFactory.getLogger(Manager.class);

    public MultipartFile convertFileToMultipartFile(File file) throws IOException {
        FileInputStream input = new FileInputStream(file);
        return new MockMultipartFile(
                file.getName(),
                file.getName(),
                "application/pdf",
                input
        );
    }

    public String extractTextFromPDF(MultipartFile file) throws IOException {
        try (InputStream inputStream = file.getInputStream(); PDDocument document = PDDocument.load(inputStream)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            stripper.setLineSeparator("\n");
            stripper.setParagraphStart("");
            stripper.setParagraphEnd("\n\n");
            stripper.setPageStart("");
            stripper.setPageEnd("\n\n");
            String text = stripper.getText(document);
            if (StringUtils.isBlank(text)) {
                throw new IOException("Nessun testo estratto dal PDF: " + file.getOriginalFilename());
            }
            log.info("PDF [{}] | Pagine [{}] | Caratteri estratti [{}]",
                    file.getOriginalFilename(), document.getNumberOfPages(), text.length());
            return text;
        }
    }

    public List<Contenuto> searchContenuti(ELSearch st) throws Exception {

        //pulizia domanda
        String s = st.getSearchTerm();
        String cleanedInput = s.replaceAll("[\"'\\;:!?]", "");
        cleanedInput = cleanedInput.replaceAll("\\s+", " ").trim();
        st.setSearchTerm(cleanedInput);

        st.setSearchTermEmbedding(generateEmbedding(st.getSearchTerm()));
        return elManager.searchContenuti(st);
    }

    public void processTutorQuery(ELSearch s, TutorChatSession cs) throws Exception {
        String originalQuery = s.getSearchTerm();
        TutorChatMessage newUserMessage = new TutorChatMessage(USER_ROLE, originalQuery);
        QueryAnalysis analysis = openAIManager.analyzeQuery(cs, originalQuery);
        QueryAnalysis.Type type = analysis.getType();
        List<Contenuto> cc = new ArrayList<>();
        List<Contenuto> newDocuments = new ArrayList<>();
        List<TutorChatMessage> history = new ArrayList<>();
        boolean newTopic = type == QueryAnalysis.Type.NEW_QUESTION;
        log.info("========== PROCESS TUTOR QUERY ==========");
        log.info("Domanda originale [{}]", originalQuery);
        log.info("Tipo domanda [{}]", type);
        log.info("Query ricerca [{}]", analysis.getSearchQuery());
        if (type == QueryAnalysis.Type.NEW_QUESTION) {
            log.info("NUOVA DOMANDA: ricerca indipendente");
            s.setSearchTerm(analysis.getSearchQuery());
            newDocuments = searchContenuti(s);
            cc = newDocuments;
        } else if (type == QueryAnalysis.Type.FOLLOW_UP) {
            log.info("APPROFONDIMENTO: ricerca contestualizzata");
            history = cs.getContextMessages();
            List<Contenuto> previousDocuments = getContextDocuments(cs);
            s.setSearchTerm(analysis.getSearchQuery());
            newDocuments = searchContenuti(s);
            cc = mergeContextDocuments(newDocuments, previousDocuments);
            log.info("Documenti precedenti [{}]", previousDocuments.size());
            log.info("Nuovi documenti [{}]", newDocuments.size());
        } else if (type == QueryAnalysis.Type.CLARIFICATION) {
            log.info("CHIARIMENTO: utilizzo contesto precedente senza nuova ricerca");
            history = cs.getContextMessages();
            cc = getContextDocuments(cs);
        }
        log.info("Messaggi di contesto [{}]", history.size());
        log.info("Documenti complessivi [{}]", cc.size());
        AIResponse r = openAIManager.processQuery(originalQuery, history, cc);
        r.setChiarimento(newTopic ? "NO" : "SI");
        TutorChatMessage response = new TutorChatMessage(SYSTEM_ROLE, r);
        if (!newDocuments.isEmpty()) {
            response.setContextDocuments(newDocuments);
            response.setAttachments(new ArrayList<>(newDocuments.subList(0, Math.min(5, newDocuments.size()))));
        }
        if (newTopic) {
            cs.setContextStartIndex(cs.getMessages().size());
            cs.setCurrentTopic(originalQuery);
        }
        cs.addMessage(newUserMessage);
        cs.addMessage(response);
        Subject currentUser = SecurityUtils.getSubject();
        LoginResult lr = (LoginResult) currentUser.getPrincipal();
        r.setCodice(lr.getCodice());
        r.setIdAbbonato(lr.getIdAbbonato());
        r.setPrompt(originalQuery);
        r.setSessionId(cs.getId());
        mapper.logRequest(r);
        log.info("=========================================");
    }

    private List<Contenuto> getContextDocuments(TutorChatSession cs) {
        Map<String, Contenuto> documents = new LinkedHashMap<>();
        List<TutorChatMessage> messages = cs.getContextMessages();
        for (int i = messages.size() - 1; i >= 0; i--) {
            TutorChatMessage m = messages.get(i);
            if (m.getContextDocuments() == null) {
                continue;
            }
            for (Contenuto c : m.getContextDocuments()) {
                String key = c.getTipoContenuto() + ":" + c.getIdContenuto();
                documents.putIfAbsent(key, c);
            }
        }
        return new ArrayList<>(documents.values());
    }

    private List<Contenuto> mergeContextDocuments(List<Contenuto> newDocuments, List<Contenuto> previousDocuments) {
        Map<String, Contenuto> documents = new LinkedHashMap<>();
        for (Contenuto c : newDocuments) {
            String key = c.getTipoContenuto() + ":" + c.getIdContenuto();
            documents.putIfAbsent(key, c);
        }
        for (Contenuto c : previousDocuments) {
            String key = c.getTipoContenuto() + ":" + c.getIdContenuto();
            documents.putIfAbsent(key, c);
        }
        return new ArrayList<>(documents.values());
    }

    public List<Double> generateEmbedding(String testo) throws Exception {
        return openAIManager.generateEmbedding(testo);
    }

    public List<ItemCronologia> loadCronologia(String codiceAbbonato) {
        return mapper.loadCronologia(codiceAbbonato);
    }

    public void deleteCronologia(String codiceAbbonato) {
        mapper.deleteCronologia(codiceAbbonato);
    }

    public List<String> loadMaterie() {
        return mapper.loadMaterie();
    }

    public void updateRating(Rating r) {
        mapper.updateRating(r);
    }
}
