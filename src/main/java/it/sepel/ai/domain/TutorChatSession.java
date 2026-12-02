package it.sepel.ai.domain;

import it.sepel.ai.logic.Manager;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonIgnore;
import it.sepel.ai.search.ContestoRispostaAI;
import it.sepel.ai.search.FonteContestoAI;
import java.util.LinkedHashMap;
import java.util.Map;

public class TutorChatSession implements Serializable {

    private String id;
    private Date startDate;
    private int contextStartIndex = 0;
    private String currentTopic;
    private List<TutorChatMessage> messages;
    private transient ContestoRispostaAI ultimoContestoAI;
    private String ultimaDomandaAutonoma;
    private transient Map<String, FonteContestoAI> fontiCitateAI = new LinkedHashMap<>();

    public TutorChatSession(String username) {
        this.id = UUID.randomUUID().toString();
        this.startDate = new Date();
        this.messages = new ArrayList();
        TutorChatMessage m = new TutorChatMessage(Manager.SYSTEM_ROLE, "Ciao " + username + " come posso aiutarti oggi?");
        addMessage(m);
    }

    public int getContextStartIndex() {
        return contextStartIndex;
    }

    public void setContextStartIndex(int contextStartIndex) {
        this.contextStartIndex = contextStartIndex;
    }

    public String getCurrentTopic() {
        return currentTopic;
    }

    public void setCurrentTopic(String currentTopic) {
        this.currentTopic = currentTopic;
    }

    public List<TutorChatMessage> getContextMessages() {
        int start = Math.max(0, Math.min(contextStartIndex, messages.size()));
        return new ArrayList<>(messages.subList(start, messages.size()));
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Date getStartDate() {
        return startDate;
    }

    public void setStartDate(Date startDate) {
        this.startDate = startDate;
    }

    public List<TutorChatMessage> getMessages() {
        return messages;
    }

    public void setMessages(List<TutorChatMessage> messages) {
        this.messages = messages;
    }

    public void addMessage(TutorChatMessage msg) {
        this.messages.add(msg);

        //ordina per data decrescente
        messages.sort((m1, m2) -> m1.getDate().compareTo(m2.getDate()));
    }

    public TutorChatMessage getLastUserMessage() {
        return this.messages.stream()
                .filter(msg -> Manager.USER_ROLE.equals(msg.getRole())) // Filtra solo i messaggi con ruolo "user"
                .max(Comparator.comparing(TutorChatMessage::getDate)) // Trova il messaggio più recente
                .orElse(null); // Restituisci null se non ci sono messaggi con ruolo "user"
    }

    public TutorChatMessage getLastSystemMessage() {
        return this.messages.stream()
                .filter(msg -> Manager.SYSTEM_ROLE.equals(msg.getRole())) // Filtra solo i messaggi con ruolo "user"
                .max(Comparator.comparing(TutorChatMessage::getDate)) // Trova il messaggio più recente
                .orElse(null); // Restituisci null se non ci sono messaggi con ruolo "user"
    }

    @JsonIgnore
    public ContestoRispostaAI getUltimoContestoAI() {
        return ultimoContestoAI;
    }

    @JsonIgnore
    public void setUltimoContestoAI(ContestoRispostaAI ultimoContestoAI) {
        this.ultimoContestoAI = ultimoContestoAI;
    }

    @JsonIgnore
    public String getUltimaDomandaAutonoma() {
        return ultimaDomandaAutonoma;
    }

    @JsonIgnore
    public void setUltimaDomandaAutonoma(String ultimaDomandaAutonoma) {
        this.ultimaDomandaAutonoma = ultimaDomandaAutonoma;
    }

    @JsonIgnore
    public boolean hasContestoAI() {
        return ultimoContestoAI != null
                && !ultimoContestoAI.fonti().isEmpty();
    }

    public void resetContestoAI() {
        ultimoContestoAI = null;
        ultimaDomandaAutonoma = null;
        if (fontiCitateAI != null) {
            fontiCitateAI.clear();
        }
    }

    @JsonIgnore
    public List<FonteContestoAI> getFontiCitateAI() {
        if (fontiCitateAI == null) {
            fontiCitateAI = new LinkedHashMap<>();
        }
        return List.copyOf(fontiCitateAI.values());
    }

    public void aggiungiFontiCitateAI(List<FonteContestoAI> fonti) {
        if (fontiCitateAI == null) {
            fontiCitateAI = new LinkedHashMap<>();
        }
        if (fonti == null) {
            return;
        }
        for (FonteContestoAI fonte : fonti) {
            if (fonte == null || fonte.idDocumento() == null) {
                continue;
            }
            fontiCitateAI.remove(fonte.idDocumento());
            fontiCitateAI.put(fonte.idDocumento(), fonte);
        }
        while (fontiCitateAI.size() > 20) {
            String primoId = fontiCitateAI.keySet().iterator().next();
            fontiCitateAI.remove(primoId);
        }
    }
}
