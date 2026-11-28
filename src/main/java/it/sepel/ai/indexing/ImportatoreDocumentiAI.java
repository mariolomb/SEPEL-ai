package it.sepel.ai.indexing;

import com.fasterxml.jackson.databind.ObjectMapper;
import it.sepel.ai.indexing.domain.DocumentoAI;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

@Component
public class ImportatoreDocumentiAI {

    private static final Path IMPORT_PATH = Paths.get("/home/mario/Scrivania/db/newai_v2_definitivo");
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DocumentoAI caricaDocumento(String tipoContenuto, Integer idContenuto) throws IOException {
        Path path = IMPORT_PATH.resolve(tipoContenuto).resolve(idContenuto + ".json");
        return caricaDocumento(path);
    }

    public DocumentoAI caricaDocumento(Path path) throws IOException {
        DocumentoAI documento = objectMapper.readValue(path.toFile(), DocumentoAI.class);
        validaDocumento(documento);
        return documento;
    }

    public List<Path> elencoDocumenti() throws IOException {
        try (Stream<Path> paths = Files.walk(IMPORT_PATH)) {
            return paths.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".json"))
                    .sorted()
                    .toList();
        }
    }

    private void validaDocumento(DocumentoAI documento) {
        if (documento.getIdContenuto() == null || documento.getTipoContenuto() == null) {
            throw new IllegalStateException("Identificativo documento mancante");
        }
        String idAtteso = documento.getTipoContenuto() + ":" + documento.getIdContenuto();
        if (!idAtteso.equals(documento.getIdDocumento())) {
            throw new IllegalStateException("Identificativo non valido: " + documento.getIdDocumento());
        }
        if (!Integer.valueOf(1).equals(documento.getVersioneFormato())) {
            throw new IllegalStateException("Versione formato non supportata: " + documento.getIdDocumento());
        }
        if (documento.getTitolo() == null || documento.getTitolo().isBlank()) {
            throw new IllegalStateException("Titolo mancante: " + documento.getIdDocumento());
        }
        if (documento.getClassificazioni() == null || documento.getClassificazioni().isEmpty()) {
            throw new IllegalStateException("Classificazioni mancanti: " + documento.getIdDocumento());
        }
    }
}
