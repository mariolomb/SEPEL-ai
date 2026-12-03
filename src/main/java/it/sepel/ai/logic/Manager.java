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
import it.sepel.ai.search.GestoreConversazioneAI;
import it.sepel.ai.search.RispostaConversazionaleAI;
import it.sepel.ai.search.FonteContestoAI;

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

    @Autowired
    private GestoreConversazioneAI gestoreConversazioneAI;

    private static final Logger log = LoggerFactory.getLogger(Manager.class);

    private List<Contenuto> creaAllegatiAI(List<FonteContestoAI> fonti) {
        Map<String, Contenuto> allegati = new LinkedHashMap<>();
        for (FonteContestoAI fonte : fonti) {
            Contenuto c = allegati.get(fonte.idDocumento());
            if (c == null) {
                c = new Contenuto();
                c.setId(fonte.idDocumento());
                c.setIdContenuto(fonte.idContenuto());
                c.setTitolo(fonte.titolo());
                c.setTipoContenuto(typeAllegatoMap.getOrDefault(
                        fonte.tipoContenuto(), fonte.tipoContenuto()));
                c.setCodiciFonti(new ArrayList<>());
                String linkBase = linkAllegatoMap.get(fonte.tipoContenuto());
                if (linkBase != null) {
                    c.setLink(linkBase + fonte.idContenuto());
                }
                if (fonte.data() != null && !fonte.data().isBlank()) {
                    c.setData(java.sql.Date.valueOf(fonte.data()));
                }
                allegati.put(fonte.idDocumento(), c);
            }
            if (fonte.codice() != null && !c.getCodiciFonti().contains(fonte.codice())) {
                c.getCodiciFonti().add(fonte.codice());
            }
        }
        return new ArrayList<>(allegati.values());
    }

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
        Subject currentUser = SecurityUtils.getSubject();
        if (!(currentUser.getPrincipal() instanceof LoginResult lr)) {
            throw new SecurityException("Utente non autenticato");
        }
        String originalQuery = s.getSearchTerm();
        if (originalQuery == null || originalQuery.isBlank()) {
            throw new IllegalArgumentException("Domanda non valida");
        }
        synchronized (cs) {
            RispostaConversazionaleAI risultato
                    = gestoreConversazioneAI.rispondi(originalQuery, cs);
            if (risultato.risposta().testo() == null
                    || risultato.risposta().testo().isBlank()) {
                throw new IllegalStateException("Risposta AI vuota");
            }
            if (!risultato.risposta().citazioniNonValide().isEmpty()) {
                throw new IllegalStateException("Citazioni AI non valide");
            }
            boolean newTopic = risultato.tipoMessaggio()
                    == QueryAnalysis.Type.NEW_QUESTION;
            AIResponse r = new AIResponse();
            r.setId(java.util.UUID.randomUUID().toString());
            r.setResponse(risultato.risposta().testo());
            r.setChiarimento(newTopic ? "NO" : "SI");
            r.setCodice(lr.getCodice());
            r.setIdAbbonato(lr.getIdAbbonato());
            r.setPrompt(originalQuery);
            r.setSessionId(cs.getId());
            long promptTokens = risultato.analisi().tokenInput()
                    + risultato.risposta().tokenInput();
            long completionTokens = risultato.analisi().tokenOutput()
                    + risultato.risposta().tokenOutput();
            if (risultato.elaborazione() != null) {
                promptTokens += risultato.elaborazione().reranking().tokenInput();
                completionTokens += risultato.elaborazione().reranking().tokenOutput();
            }
            r.setPromptTokens(promptTokens);
            r.setCompletionTokens(completionTokens);
            r.setTotalTokens(promptTokens + completionTokens);
            TutorChatMessage newUserMessage
                    = new TutorChatMessage(USER_ROLE, originalQuery);
            TutorChatMessage response
                    = new TutorChatMessage(SYSTEM_ROLE, r);
            response.setAttachments(
                    creaAllegatiAI(risultato.risposta().fontiCitate()));
            mapper.logRequest(r);
            if (newTopic) {
                cs.setContextStartIndex(cs.getMessages().size());
                cs.setCurrentTopic(originalQuery);
                cs.resetContestoAI();
            }
            cs.addMessage(newUserMessage);
            cs.addMessage(response);
            cs.setUltimoContestoAI(risultato.contesto());
            cs.aggiungiFontiCitateAI(
                    risultato.risposta().fontiCitate());
            if (risultato.ricercaEseguita()
                    && risultato.domandaAutonoma() != null
                    && !risultato.domandaAutonoma().isBlank()) {
                cs.setUltimaDomandaAutonoma(risultato.domandaAutonoma());
            }
            log.info("TUTOR AI | SESSIONE [{}] | TIPO [{}] | RICERCA [{}] | ALLEGATI [{}] | TOKEN [{}] | TEMPO [{} ms]",
                    cs.getId(),
                    risultato.tipoMessaggio(),
                    risultato.ricercaEseguita(),
                    response.getAttachments().size(),
                    r.getTotalTokens(),
                    risultato.tempoComplessivo());
        }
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
