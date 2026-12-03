package it.sepel.shared.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

public final class ImprontaDocumentoAI {

    private static final ObjectMapper mapper = new ObjectMapper();

    private ImprontaDocumentoAI() {
    }

    public record Impronte(
            String hashTesto,
            String hashClassificazioni,
            String hashMetadati) {

    }

    public static Impronte calcola(Object documento) throws Exception {
        JsonNode node = mapper.valueToTree(documento);
        if (!node.isObject()) {
            throw new IllegalArgumentException("Documento JSON non valido");
        }
        return new Impronte(
                hashTesto(node),
                hashClassificazioni(node),
                hashMetadati(node));
    }

    private static String hashTesto(JsonNode d) throws Exception {
        ObjectNode node = mapper.createObjectNode();
        aggiungiCampo(node, d, "testo");
        ArrayNode parti = node.putArray("parti");
        JsonNode originali = d.path("parti");
        if (originali.isArray()) {
            for (JsonNode p : originali) {
                ObjectNode parte = mapper.createObjectNode();
                aggiungiCampo(parte, p, "idParte");
                aggiungiCampo(parte, p, "numeroParte");
                aggiungiCampo(parte, p, "titolo");
                aggiungiCampo(parte, p, "tipoParte");
                aggiungiCampo(parte, p, "testo");
                parti.add(parte);
            }
        }
        return sha256(node);
    }

    private static String hashClassificazioni(JsonNode d) throws Exception {
        List<String> classificazioni = new ArrayList<>();
        JsonNode originali = d.path("classificazioni");
        if (originali.isArray()) {
            for (JsonNode c : originali) {
                ObjectNode classificazione = mapper.createObjectNode();
                aggiungiCampo(classificazione, c, "idMateria");
                aggiungiCampo(classificazione, c, "materia");
                aggiungiCampo(classificazione, c, "idArgomento");
                aggiungiCampo(classificazione, c, "argomento");
                aggiungiCampo(classificazione, c, "idOggetto");
                aggiungiCampo(classificazione, c, "oggetto");
                classificazioni.add(mapper.writeValueAsString(classificazione));
            }
        }
        Collections.sort(classificazioni);
        return sha256(mapper.valueToTree(classificazioni.stream().distinct().toList()));
    }

    private static String hashMetadati(JsonNode d) throws Exception {
        ObjectNode node = mapper.createObjectNode();
        aggiungiCampo(node, d, "idDocumento");
        aggiungiCampo(node, d, "idContenuto");
        aggiungiCampo(node, d, "tipoContenuto");
        aggiungiCampo(node, d, "titolo");
        aggiungiCampo(node, d, "sottotitolo");
        aggiungiCampo(node, d, "autore");
        aggiungiCampo(node, d, "data");
        aggiungiCampo(node, d, "versioneFormato");
        return sha256(node);
    }

    private static void aggiungiCampo(ObjectNode destinazione, JsonNode origine, String campo) {
        JsonNode valore = origine.get(campo);
        if (valore == null || valore.isNull()) {
            destinazione.putNull(campo);
        } else {
            destinazione.set(campo, valore);
        }
    }

    private static String sha256(JsonNode node) throws Exception {
        byte[] bytes = mapper.writeValueAsBytes(node);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes));
    }
}
