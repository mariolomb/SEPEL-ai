package it.sepel.ai.indexing;

import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SimulatoreIndicizzazioneAI {

    private static final Logger log = LoggerFactory.getLogger(SimulatoreIndicizzazioneAI.class);
    private final ImportatoreDocumentiAI importatore;
    private final ChunkerAI chunker;

    public SimulatoreIndicizzazioneAI(ImportatoreDocumentiAI importatore, ChunkerAI chunker) {
        this.importatore = importatore;
        this.chunker = chunker;
    }

    public void simulaDocumento(String tipoContenuto, Integer idContenuto) throws Exception {
        long start = System.currentTimeMillis();
        DocumentoAI documento = importatore.caricaDocumento(tipoContenuto, idContenuto);
        List<DocumentoChunk> chunks = chunker.creaChunks(documento);
        verificaIntegritaDocumento(documento, chunks);
        int totaleToken = chunks.stream().mapToInt(DocumentoChunk::getNumeroToken).sum();
        int maxToken = chunks.stream().mapToInt(DocumentoChunk::getNumeroToken).max().orElse(0);
        int minToken = chunks.stream().mapToInt(DocumentoChunk::getNumeroToken).min().orElse(0);
        log.info("DOCUMENTO [{}] | chunk [{}] | token totali [{}] | min [{}] | max [{}] | durata [{} ms]",
                documento.getIdDocumento(), chunks.size(), totaleToken, minToken, maxToken, System.currentTimeMillis() - start);
        for (DocumentoChunk chunk : chunks) {
            if (chunk.getNumeroToken() > ConfigurazioneChunking.MAX_TOKEN) {
                throw new IllegalStateException("Chunk oltre limite: " + chunk.getId());
            }
        }
    }

    private void verificaIntegritaTesto(String testo, List<DocumentoChunk> chunks) {
        if (testo == null || testo.isBlank()) {
            return;
        }
        int coperto = 0;
        int precedenteInizio = -1;
        for (DocumentoChunk chunk : chunks) {
            int inizio = chunk.getOffsetInizio();
            int fine = chunk.getOffsetFine();
            String frammento = chunk.getTestoChunk();
            if (inizio < 0 || fine > testo.length() || fine <= inizio) {
                throw new IllegalStateException("Offset non validi: " + chunk.getId());
            }
            if (inizio <= precedenteInizio) {
                throw new IllegalStateException("Ordine chunk non valido: " + chunk.getId());
            }
            if (frammento == null || frammento.isBlank()) {
                throw new IllegalStateException("Chunk vuoto: " + chunk.getId());
            }
            if (!testo.substring(inizio, fine).equals(frammento)) {
                throw new IllegalStateException("Testo chunk non corrispondente: " + chunk.getId());
            }
            if (inizio > coperto && !testo.substring(coperto, inizio).isBlank()) {
                throw new IllegalStateException("Testo perso tra offset " + coperto + " e " + inizio + ": " + chunk.getId());
            }
            coperto = Math.max(coperto, fine);
            precedenteInizio = inizio;
        }
        if (coperto < testo.length() && !testo.substring(coperto).isBlank()) {
            throw new IllegalStateException("Porzione finale del testo persa: " + coperto + "/" + testo.length());
        }
    }

    private void verificaIntegritaDocumento(DocumentoAI documento, List<DocumentoChunk> chunks) {
        verificaIntegritaTesto(documento.getTesto(), chunks.stream()
                .filter(c -> c.getIdParte() == null)
                .toList());
        if (documento.getParti() != null) {
            for (ParteDocumentoAI parte : documento.getParti()) {
                verificaIntegritaTesto(parte.getTesto(), chunks.stream()
                        .filter(c -> Objects.equals(c.getIdParte(), parte.getIdParte()))
                        .toList());
            }
        }
    }

    public void simulaCampione() throws Exception {
        simulaDocumento("QUESITO", 704506);
        simulaDocumento("ARTICOLO_FOCUS", 27579);
        simulaDocumento("ARTICOLO_RIVISTA", 28024);
        simulaDocumento("NORMATIVA", 102274);
        simulaDocumento("NORMATIVA", 125217);
        simulaDocumento("GIURISPRUDENZA", 114414);
    }

    public void simulaTutti() throws Exception {
        long start = System.currentTimeMillis();
        List<Path> paths = importatore.elencoDocumenti();
        Map<String, Statistiche> statistiche = new TreeMap<>();
        Statistiche totale = new Statistiche();
        int elaborati = 0;
        int errori = 0;
        long[] distribuzione = new long[6];
        log.info("INIZIO SIMULAZIONE MASSIVA: {} documenti", paths.size());
        for (Path path : paths) {
            try {
                DocumentoAI documento = importatore.caricaDocumento(path);
                List<DocumentoChunk> chunks = chunker.creaChunks(documento);
                verificaIntegritaDocumento(documento, chunks);
                for (DocumentoChunk chunk : chunks) {
                    if (chunk.getNumeroToken() <= 0 || chunk.getNumeroToken() > ConfigurazioneChunking.MAX_TOKEN) {
                        throw new IllegalStateException("Dimensione chunk non valida: " + chunk.getId());
                    }
                }
                statistiche.computeIfAbsent(documento.getTipoContenuto(), k -> new Statistiche()).aggiungi(chunks);
                totale.aggiungi(chunks);
                for (DocumentoChunk chunk : chunks) {
                    int fascia = Math.min((chunk.getNumeroToken() - 1) / 200, 5);
                    distribuzione[fascia]++;
                }
            } catch (Exception e) {
                errori++;
                log.error("ERRORE [{}]: {}", path, e.getMessage());
            }
            elaborati++;
            if (elaborati % 1000 == 0) {
                log.info("PROGRESSO [{}/{}] | chunks [{}] | tokens [{}] | errori [{}] | durata [{} s]",
                        elaborati, paths.size(), totale.chunks, totale.tokens, errori,
                        (System.currentTimeMillis() - start) / 1000);
            }
        }
        System.out.println("\n=== STATISTICHE PER TIPOLOGIA ===");
        System.out.printf("%-25s %10s %10s %15s %10s %10s %10s%n",
                "TIPO", "DOCUMENTI", "CHUNKS", "TOKENS", "MEDIA", "MIN", "MAX");
        for (Map.Entry<String, Statistiche> entry : statistiche.entrySet()) {
            stampaStatistiche(entry.getKey(), entry.getValue());
        }
        stampaStatistiche("TOTALE", totale);
        System.out.println("\n=== DISTRIBUZIONE TOKEN PER CHUNK ===");
        for (int i = 0; i < distribuzione.length; i++) {
            System.out.printf("%4d - %4d : %,d%n", i * 200 + 1, (i + 1) * 200, distribuzione[i]);
        }
        System.out.println("\n=== RISULTATO FINALE ===");
        System.out.println("Documenti candidati: " + paths.size());
        System.out.println("Documenti elaborati correttamente: " + totale.documenti);
        System.out.println("Documenti con un solo chunk: " + totale.documentiConUnChunk);
        System.out.println("Errori: " + errori);
        System.out.println("Chunk complessivi: " + totale.chunks);
        System.out.println("Token complessivi: " + totale.tokens);
        System.out.println("Massimo chunk per documento: " + totale.maxChunksDocumento);
        System.out.println("Durata secondi: " + (System.currentTimeMillis() - start) / 1000);
    }

    private void stampaStatistiche(String tipo, Statistiche s) {
        System.out.printf("%-25s %,10d %,10d %,15d %10.1f %10d %10d%n",
                tipo, s.documenti, s.chunks, s.tokens,
                s.chunks == 0 ? 0.0 : (double) s.tokens / s.chunks,
                s.chunks == 0 ? 0 : s.minToken, s.maxToken);
    }

    private static class Statistiche {

        long documenti;
        long documentiConUnChunk;
        long chunks;
        long tokens;
        int minToken = Integer.MAX_VALUE;
        int maxToken;
        int maxChunksDocumento;

        void aggiungi(List<DocumentoChunk> lista) {
            documenti++;
            chunks += lista.size();
            maxChunksDocumento = Math.max(maxChunksDocumento, lista.size());
            if (lista.size() == 1) {
                documentiConUnChunk++;
            }
            for (DocumentoChunk c : lista) {
                tokens += c.getNumeroToken();
                minToken = Math.min(minToken, c.getNumeroToken());
                maxToken = Math.max(maxToken, c.getNumeroToken());
            }
        }
    }
}
