package it.sepel.ai.task;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.sepel.ai.indexing.ChunkerAI;
import it.sepel.ai.indexing.GeneratoreEmbeddingAI;
import it.sepel.ai.indexing.IndicizzatoreIncrementaleAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.RichiestaIndicizzazioneAI;
import it.sepel.ai.mapper.ApplicationMapper;
import it.sepel.ai.mapper.CodaIndicizzazioneAIMapper;
import it.sepel.ai.search.portale.CacheRicercaPortaleAI;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.DependsOn;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@DependsOn("loadAppConfig")
@ConditionalOnProperty(
        name = "sepel.indexing.incremental.enabled",
        havingValue = "true",
        matchIfMissing = false)
public class SchedulerIndicizzazioneAI {

    private static final Logger log = LoggerFactory.getLogger(SchedulerIndicizzazioneAI.class);
    private static final String LOCK_NAME = "SEPEL_AI_INDICIZZAZIONE_INCREMENTALE";
    private static final int MAX_RICHIESTE = 20;
    private static final int MAX_TENTATIVI = 5;
    private final DataSource dataSource;
    private final CodaIndicizzazioneAIMapper codaMapper;
    private final IndicizzatoreIncrementaleAI indicizzatore;
    private final ObjectMapper objectMapper;

    public SchedulerIndicizzazioneAI(
            DataSource dataSource,
            CodaIndicizzazioneAIMapper codaMapper,
            ApplicationMapper applicationMapper,
            ElasticsearchClient client,
            ChunkerAI chunker,
            CacheRicercaPortaleAI cache,
            ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.codaMapper = codaMapper;
        this.objectMapper = objectMapper;
        this.indicizzatore = new IndicizzatoreIncrementaleAI(
                client,
                applicationMapper,
                chunker,
                new GeneratoreEmbeddingAI(),
                cache);
    }

    @Scheduled(fixedDelayString = "${sepel.indexing.incremental.delay-ms:30000}",
            initialDelayString = "${sepel.indexing.incremental.initial-delay-ms:10000}")
    public void execute() {
        try (Connection connection = dataSource.getConnection()) {
            if (!acquisisciLock(connection)) {
                log.debug("AI CODA | elaborazione gia in corso");
                return;
            }
            try {
                verificaLock(connection);
                int recuperate = codaMapper.recuperaInterrotte();
                if (recuperate > 0) {
                    log.warn("AI CODA | richieste interrotte recuperate [{}]", recuperate);
                }
                List<RichiestaIndicizzazioneAI> richieste
                        = codaMapper.caricaRichieste(MAX_RICHIESTE);
                if (richieste.isEmpty()) {
                    return;
                }
                log.info("AI CODA | richieste da elaborare [{}]", richieste.size());
                for (RichiestaIndicizzazioneAI richiesta : richieste) {
                    verificaLock(connection);
                    elabora(connection, richiesta);
                }
            } finally {
                rilasciaLock(connection);
            }
        } catch (Exception e) {
            log.error("AI CODA | errore scheduler", e);
        }
    }

    private void elabora(Connection connection,
            RichiestaIndicizzazioneAI richiesta) throws Exception {
        String token = UUID.randomUUID().toString();
        String id = richiesta.idDocumento();
        long versione = richiesta.versione();
        int aggiornate = codaMapper.prendiInCarico(id, versione, token);
        if (aggiornate != 1) {
            log.debug("AI CODA | richiesta modificata o non disponibile [{}]", id);
            return;
        }
        long start = System.currentTimeMillis();
        try {
            log.info("AI CODA | documento [{}] | operazione [{}] | versione [{}] | tentativo [{}]",
                    id, richiesta.operazione(), versione, richiesta.tentativi() + 1);
            verificaLock(connection);
            switch (richiesta.operazione()) {
                case "UPSERT" ->
                    indicizza(richiesta);
                case "DELETE" ->
                    indicizzatore.cancella(
                            richiesta.tipoContenuto(), richiesta.idContenuto());
                default ->
                    throw new IllegalArgumentException(
                            "Operazione non supportata: " + richiesta.operazione());
            }
        } catch (Exception e) {
            verificaLock(connection);
            String errore = descriviErrore(e);
            int ritardo = calcolaRitardo(richiesta.tentativi() + 1);
            int esito = codaMapper.registraErrore(
                    id, versione, token, errore, ritardo, MAX_TENTATIVI);
            if (esito != 1) {
                throw new IllegalStateException(
                        "Impossibile registrare errore per " + id, e);
            }
            log.error("AI CODA | ERRORE [{}] | versione [{}] | tentativo [{}]",
                    id, versione, richiesta.tentativi() + 1, e);
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                throw e;
            }
            return;
        }
        verificaLock(connection);
        int completate = codaMapper.completa(id, versione, token);
        if (completate != 1) {
            throw new IllegalStateException("Completamento coda non riuscito: " + id);
        }
        log.info("AI CODA | ELABORAZIONE TERMINATA [{}] | versione [{}] | tempo [{} ms]",
                id, versione, System.currentTimeMillis() - start);
    }

    private void indicizza(RichiestaIndicizzazioneAI richiesta) throws Exception {
        if (richiesta.documentoJson() == null || richiesta.documentoJson().isBlank()) {
            throw new IllegalArgumentException(
                    "JSON mancante: " + richiesta.idDocumento());
        }
        DocumentoAI documento = objectMapper.readValue(
                richiesta.documentoJson(), DocumentoAI.class);
        if (!richiesta.idDocumento().equals(documento.getIdDocumento())
                || !richiesta.idContenuto().equals(documento.getIdContenuto())
                || !richiesta.tipoContenuto().equals(documento.getTipoContenuto())) {
            throw new IllegalStateException("Documento JSON non coerente con la coda");
        }
        indicizzatore.indicizza(documento);
    }

    private int calcolaRitardo(int tentativo) {
        return Math.min(900, 60 * (1 << Math.min(
                4, Math.max(0, tentativo - 1))));
    }

    private String descriviErrore(Exception e) {
        String errore = e.getClass().getSimpleName() + ": " + e.getMessage();
        return errore.length() > 2000
                ? errore.substring(0, 2000)
                : errore;
    }

    private boolean acquisisciLock(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT GET_LOCK(?, 0)")) {
            ps.setString(1, LOCK_NAME);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Risposta GET_LOCK mancante");
                }
                int esito = rs.getInt(1);
                if (rs.wasNull()) {
                    throw new SQLException("Errore acquisizione lock MySQL");
                }
                return esito == 1;
            }
        }
    }

    private void verificaLock(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT IS_USED_LOCK(?) = CONNECTION_ID()")) {
            ps.setString(1, LOCK_NAME);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getInt(1) != 1) {
                    throw new SQLException("Lock indicizzazione non piu posseduto");
                }
            }
        }
    }

    private void rilasciaLock(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT RELEASE_LOCK(?)")) {
            ps.setString(1, LOCK_NAME);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getInt(1) != 1) {
                    throw new SQLException("Rilascio lock MySQL non riuscito");
                }
            }
        } catch (SQLException e) {
            try {
                connection.abort(Runnable::run);
            } catch (Exception abortError) {
                e.addSuppressed(abortError);
            }
            throw e;
        }
    }
}
