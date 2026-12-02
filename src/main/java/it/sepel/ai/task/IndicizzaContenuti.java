package it.sepel.ai.task;

import com.fasterxml.jackson.databind.ObjectMapper;
import it.sepel.ai.domain.Contenuto;
import it.sepel.ai.domain.ContenutoSearch;
import it.sepel.ai.elasticsearch.ELManager;
import it.sepel.ai.mapper.ApplicationMapper;
import it.sepel.ai.openai.OpenAIManager;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Service
@ConditionalOnProperty(
        name = "sepel.indexing.legacy.enabled",
        havingValue = "true",
        matchIfMissing = false)
public class IndicizzaContenuti {

    private static final Logger log = LoggerFactory.getLogger(IndicizzaContenuti.class);

    @Autowired
    ApplicationMapper mapper;

    @Autowired
    ELManager elManager;

    @Autowired
    OpenAIManager openAiManager;

    //ogni minuto verifica se ci sono dei contenuti da indicizzare con fixDelay una esecuzione aspetta che
    //la precedente eventualmente ancora in esecuzione finisca prima di partire. se non fosse cosi
    //potrebbero girare 2 esecuzioni sugli stessi dati (se la prima ci mette piu di 60 secondi come
    //sulle indicizzazioni massive)
    @Scheduled(fixedDelay = 60000)
    public void execute() {
        log.info("Loading contenuti to index");
        ObjectMapper objectMapper = new ObjectMapper();
        ContenutoSearch cs = new ContenutoSearch();
        cs.setStato("TO_INDEX");
        List<Contenuto> cc = mapper.searchContenuti(cs);
        log.info("Found [" + cc.size() + "] contenuti to index");
        for (Contenuto c : cc) {
            c.setStato("INDEXED");
            c.setEsitoIndicizzazione("OK");
            try {
                List<Double> embedding = openAiManager.generateEmbedding(c.getTesto());
                c.setEmbedding(embedding);
                elManager.saveContenuto(c);
                String embeddingString = objectMapper.writeValueAsString(c.getEmbedding());
                c.setEmbeddingString(embeddingString);
            } catch (Exception e) {
                log.error("ERRORE indicizzazione contenuto in EL", e);
                c.setStato("ERROR");
                c.setEsitoIndicizzazione(e.getMessage());
            }
            mapper.indicizzaContenuto(c);
        }
    }

    /*
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void runEmbeddingTest() throws Exception {
        testEmbedding();
    }

    public void testEmbedding() throws Exception {
        Integer[] ids = {663811, 677615, 695853, 704506, 704197};
        log.info("========== TEST COMPATIBILITA EMBEDDING ==========");
        for (Integer id : ids) {
            Contenuto c = elManager.loadContenutoFromELByIdAndTipo(id, "QUESITO");
            if (c == null) {
                log.warn("Contenuto non trovato [{}]", id);
                continue;
            }
            List<Double> oldEmbedding = c.getEmbedding();
            if (oldEmbedding == null || oldEmbedding.isEmpty()) {
                log.warn("Embedding non presente [{}]", id);
                continue;
            }
            List<Double> newEmbedding = openAiManager.generateEmbedding(c.getTesto());
            double similarity = cosineSimilarity(oldEmbedding, newEmbedding);
            log.info("ID [{}] Data [{}] Dimensioni [{}] Similarita [{}] Titolo [{}]",
                    id, c.getData(), oldEmbedding.size(), similarity, c.getTitolo());
        }
        log.info("==================================================");
    }

    private double cosineSimilarity(List<Double> a, List<Double> b) {
        if (a.size() != b.size()) {
            throw new IllegalArgumentException("Dimensioni embedding differenti");
        }
        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.size(); i++) {
            double x = a.get(i);
            double y = b.get(i);
            dotProduct += x * y;
            normA += x * x;
            normB += y * y;
        }
        if (normA == 0.0 || normB == 0.0) {
            throw new IllegalArgumentException("Embedding con norma zero");
        }
        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }
     */
}
