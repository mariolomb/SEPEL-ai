package it.sepel.ai.controllers;

import it.sepel.ai.search.portale.RicercaPortaleAI;
import it.sepel.ai.search.portale.RichiestaRicercaPortaleAI;
import it.sepel.ai.search.portale.RisultatoRicercaPortaleAI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RicercaPortaleController {

    private static final Logger log = LoggerFactory.getLogger(RicercaPortaleController.class);
    private final RicercaPortaleAI ricercaPortale;
    private final String apiKey;

    public RicercaPortaleController(
            RicercaPortaleAI ricercaPortale,
            @Value("${sepel.ricerca.api-key:}") String apiKey) {
        this.ricercaPortale = ricercaPortale;
        this.apiKey = apiKey;
    }

    @PostMapping("/api/ricerca-portale")
    public ResponseEntity<?> cerca(
            @RequestBody RichiestaRicercaPortaleAI richiesta,
            @RequestHeader(value = "X-API-Key", required = false) String chiave) {
        if (!autorizzato(chiave)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body("Accesso non autorizzato");
        }
        try {
            RisultatoRicercaPortaleAI risultato
                    = ricercaPortale.cerca(richiesta, "PORTALE");
            return ResponseEntity.ok(risultato);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body("Richiesta non valida");
        } catch (Exception ex) {
            log.error("Errore ricerca portale", ex);
            return ResponseEntity.internalServerError()
                    .body("Errore durante la ricerca");
        }
    }

    private boolean autorizzato(String chiave) {
        if (apiKey == null || apiKey.isBlank() || chiave == null) {
            return false;
        }
        return MessageDigest.isEqual(
                apiKey.getBytes(StandardCharsets.UTF_8),
                chiave.getBytes(StandardCharsets.UTF_8));
    }
}
