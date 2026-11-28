package it.sepel.ai.indexing;

import it.sepel.ai.indexing.domain.ClassificazioneAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.stereotype.Component;

@Component
public class ChunkerAI {

    private final TokenizerAI tokenizer;

    public ChunkerAI(TokenizerAI tokenizer) {
        this.tokenizer = tokenizer;
    }

    public List<DocumentoChunk> creaChunks(DocumentoAI documento) {
        List<DocumentoChunk> chunks = new ArrayList<>();
        aggiungiChunks(documento, null, documento.getTesto(), chunks);
        if (documento.getParti() != null) {
            for (ParteDocumentoAI parte : documento.getParti()) {
                aggiungiChunks(documento, parte, parte.getTesto(), chunks);
            }
        }
        if (chunks.isEmpty()) {
            throw new IllegalStateException("Nessun chunk generato: " + documento.getIdDocumento());
        }
        for (int i = 0; i < chunks.size(); i++) {
            DocumentoChunk chunk = chunks.get(i);
            chunk.setNumeroChunk(i);
            chunk.setTotaleChunk(chunks.size());
            chunk.setId(documento.getIdDocumento() + ":" + i);
        }
        return chunks;
    }

    private void aggiungiChunks(DocumentoAI documento, ParteDocumentoAI parte, String testo, List<DocumentoChunk> chunks) {
        if (testo == null || testo.isBlank()) {
            return;
        }
        DocumentoChunk modello = creaChunkBase(documento, parte);
        int tokenMetadati = tokenizer.contaToken(TestoEmbeddingAI.build(modello));
        int budget = ConfigurazioneChunking.MAX_TOKEN - tokenMetadati - 8;
        if (budget <= ConfigurazioneChunking.OVERLAP_TOKEN) {
            throw new IllegalStateException("Metadati troppo lunghi: " + documento.getIdDocumento());
        }
        int inizio = 0;
        while (inizio < testo.length()) {
            int fine = trovaFineChunk(testo, inizio, budget);
            DocumentoChunk chunk = creaChunkBase(documento, parte);
            chunk.setTestoChunk(testo.substring(inizio, fine));
            int token = tokenizer.contaToken(TestoEmbeddingAI.build(chunk));
            while (token > ConfigurazioneChunking.MAX_TOKEN && fine > inizio) {
                fine = testo.offsetByCodePoints(fine, -1);
                chunk.setTestoChunk(testo.substring(inizio, fine));
                token = tokenizer.contaToken(TestoEmbeddingAI.build(chunk));
            }
            if (fine <= inizio) {
                throw new IllegalStateException("Impossibile suddividere: " + documento.getIdDocumento());
            }
            if (!chunk.getTestoChunk().isBlank()) {
                chunk.setOffsetInizio(inizio);
                chunk.setOffsetFine(fine);
                chunk.setNumeroToken(token);
                chunks.add(chunk);
            }
            if (fine == testo.length()) {
                break;
            }
            int prossimoInizio = trovaInizioOverlap(testo, inizio, fine);
            inizio = prossimoInizio > inizio ? prossimoInizio : fine;
        }
    }

    private int trovaFineChunk(String testo, int inizio, int budget) {
        int fine = trovaLimiteToken(testo, inizio, budget);
        if (fine == testo.length()) {
            return fine;
        }
        int minimo = inizio + (int) ((fine - inizio) * 0.65);
        String[] separatori = {"\n\n", ". ", ";\n", "\n", "; ", " "};
        for (String separatore : separatori) {
            int posizione = testo.lastIndexOf(separatore, fine - separatore.length());
            if (posizione >= minimo && posizione >= inizio) {
                return posizione + separatore.length();
            }
        }
        return fine;
    }

    private int trovaLimiteToken(String testo, int inizio, int budget) {
        int basso = inizio;
        int alto = testo.length();
        int migliore = inizio;
        while (basso <= alto) {
            int medio = basso + (alto - basso) / 2;
            int fine = confineUnicode(testo, medio);
            int token = tokenizer.contaToken(testo.substring(inizio, fine));
            if (token <= budget) {
                migliore = Math.max(migliore, fine);
                basso = medio + 1;
            } else {
                alto = medio - 1;
            }
        }
        return migliore;
    }

    private int trovaInizioOverlap(String testo, int inizio, int fine) {
        int basso = inizio;
        int alto = fine;
        int migliore = fine;
        while (basso <= alto) {
            int medio = basso + (alto - basso) / 2;
            int posizione = confineUnicode(testo, medio);
            int token = tokenizer.contaToken(testo.substring(posizione, fine));
            if (token <= ConfigurazioneChunking.OVERLAP_TOKEN) {
                migliore = Math.min(migliore, posizione);
                alto = medio - 1;
            } else {
                basso = medio + 1;
            }
        }
        if (migliore > inizio && migliore < fine) {
            for (int i = migliore; i < fine; i++) {
                if (Character.isWhitespace(testo.charAt(i))) {
                    if (i + 1 < fine) {
                        return i + 1;
                    }
                    break;
                }
            }
        }
        return migliore;
    }

    private int confineUnicode(String testo, int posizione) {
        if (posizione > 0 && posizione < testo.length()
                && Character.isLowSurrogate(testo.charAt(posizione))
                && Character.isHighSurrogate(testo.charAt(posizione - 1))) {
            return posizione - 1;
        }
        return posizione;
    }

    private DocumentoChunk creaChunkBase(DocumentoAI documento, ParteDocumentoAI parte) {
        DocumentoChunk chunk = new DocumentoChunk();
        chunk.setIdDocumento(documento.getIdDocumento());
        chunk.setIdContenuto(documento.getIdContenuto());
        chunk.setTipoContenuto(documento.getTipoContenuto());
        chunk.setTitolo(documento.getTitolo());
        chunk.setAutore(documento.getAutore());
        chunk.setData(documento.getData());
        chunk.setModelloEmbedding(ConfigurazioneChunking.MODELLO_EMBEDDING);
        chunk.setVersioneChunking(ConfigurazioneChunking.VERSIONE_CHUNKING);
        if (parte != null) {
            chunk.setIdParte(parte.getIdParte());
            chunk.setNumeroParte(parte.getNumeroParte());
            chunk.setTitoloParte(parte.getTitolo());
            chunk.setTipoParte(parte.getTipoParte());
        }
        if (documento.getClassificazioni() != null) {
            chunk.setClassificazioni(new ArrayList<>(documento.getClassificazioni()));
            chunk.setIdMaterie(estraiIds(documento.getClassificazioni(), ClassificazioneAI::getIdMateria));
            chunk.setIdArgomenti(estraiIds(documento.getClassificazioni(), ClassificazioneAI::getIdArgomento));
            chunk.setIdOggetti(estraiIds(documento.getClassificazioni(), ClassificazioneAI::getIdOggetto));
        }
        return chunk;
    }

    private List<Integer> estraiIds(List<ClassificazioneAI> classificazioni, Function<ClassificazioneAI, Integer> getter) {
        return classificazioni.stream()
                .filter(Objects::nonNull)
                .map(getter)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }
}
