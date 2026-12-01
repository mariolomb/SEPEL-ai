package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.embedding.EmbeddingRequest;
import it.sepel.ai.indexing.ConfigurazioneChunking;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

public class TestCoordinatoreRicercaAI {

    private static final List<String> DOMANDE = List.of(
            "Come si attribuisce il cognome materno ai figli?",
            "Cosa prevede l'articolo 12 del DPR 396/2000?",
            "Quali sono oggi i requisiti per il riconoscimento della cittadinanza italiana per discendenza?");

    public static void main(String[] args) throws Exception {
        TassonomiaSepelAI tassonomia = TestFactoryAI.caricaTassonomia();
        AnalizzatoreDomandaAI analizzatore = new AnalizzatoreDomandaAI("gpt-4o", tassonomia);
        String apiKey = System.getProperty("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            apiKey = System.getenv("OPENAI_API_KEY");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OPENAI_API_KEY non valorizzata");
        }
        OpenAiService service = new OpenAiService(apiKey, Duration.ofSeconds(120));
        GeneratoreEmbeddingDomandaAI generatoreEmbedding = testo -> {
            EmbeddingRequest request = EmbeddingRequest.builder()
                    .model(ConfigurazioneChunking.MODELLO_EMBEDDING)
                    .input(List.of(testo))
                    .build();
            List<Float> embedding = service.createEmbeddings(request)
                    .getData().get(0).getEmbedding().stream()
                    .map(Double::floatValue).toList();
            if (embedding.size() != ConfigurazioneChunking.DIMENSIONI_EMBEDDING
                    || embedding.stream().anyMatch(v -> !Float.isFinite(v))) {
                throw new IllegalStateException("Embedding domanda non valido");
            }
            return embedding;
        };
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            CoordinatoreRicercaAI coordinatore = new CoordinatoreRicercaAI(
                    analizzatore,
                    generatoreEmbedding,
                    new MotoreRicercaAI(client),
                    new RicercaRiferimentiAI(client),
                    new RicercaArticoliAI(client),
                    new CaricatoreMetadatiAI(client),
                    new DeduplicatoreFontiAI());
            for (int i = 0; i < DOMANDE.size(); i++) {
                String domanda = DOMANDE.get(i);
                System.out.println("\n============================================================");
                System.out.println("TEST " + (i + 1));
                System.out.println("DOMANDA: " + domanda);
                System.out.println("============================================================");
                RisultatoRetrievalAI risultato = coordinatore.cerca(domanda);
                stampaAnalisi(risultato.analisi());
                stampaRiferimenti(risultato.risultatiRiferimenti());
                stampaCandidati(risultato.candidati());
                stampaStatistiche(risultato);
                verificaIntegrita(risultato);
                verificaFontiAttese(i, risultato);
            }
            System.out.println("\n========== TEST INTEGRATO COMPLETATO ==========");
        }
    }

    private static void stampaAnalisi(AnalisiDomandaAI a) {
        System.out.println("\n========== ANALISI DOMANDA ==========");
        System.out.println("ORIGINALE: " + a.domandaOriginale());
        System.out.println("SEMANTICA: " + a.domandaSemantica());
        System.out.println("TESTUALE: " + a.ricercaTestuale());
        System.out.println("FATTISPECIE: " + a.fattispecie());
        System.out.println("SINONIMI: " + a.sinonimi());
        System.out.println("CLASSIFICAZIONI: " + a.classificazioni());
        System.out.println("DISCIPLINA ATTUALE: " + a.disciplinaAttuale());
        System.out.println("DATA RIFERIMENTO: " + a.dataRiferimento());
        System.out.println("ANNO RIFERIMENTO: " + a.annoRiferimento());
        System.out.println("PERIODO RIFERIMENTO: " + a.periodoRiferimento());
        System.out.println("SOTTODOMANDE: " + a.sottodomande());
        System.out.println("\nRIFERIMENTI STRUTTURATI:");
        for (RiferimentoGiuridicoAI r : a.riferimentiGiuridici()) {
            System.out.println(r);
        }
    }

    private static void stampaRiferimenti(List<RisultatoRiferimentoAI> risultati) {
        System.out.println("\n========== RICERCA DETERMINISTICA ==========");
        for (RisultatoRiferimentoAI r : risultati) {
            System.out.println("\nRIFERIMENTO: " + r.riferimento().riferimentoOriginale());
            System.out.println("ORIGINE: " + r.riferimento().origine());
            System.out.println("ESITO: " + r.esito());
            System.out.println("TOTALE RISULTATI: " + r.totaleRisultati());
            for (DocumentoAI d : r.documenti()) {
                System.out.println("  " + d.getIdDocumento() + " | " + d.getTitolo());
            }
        }
    }

    private static void stampaCandidati(List<CandidatoRicercaAI> candidati) {
        System.out.println("\n========== CANDIDATI FINALI ==========");
        Map<String, List<CandidatoRicercaAI>> perTipo = new TreeMap<>();
        for (CandidatoRicercaAI c : candidati) {
            perTipo.computeIfAbsent(c.getDocumento().getTipoContenuto(),
                    k -> new java.util.ArrayList<>()).add(c);
        }
        for (Map.Entry<String, List<CandidatoRicercaAI>> entry : perTipo.entrySet()) {
            System.out.println("\n========== " + entry.getKey()
                    + " [" + entry.getValue().size() + "] ==========");
            for (CandidatoRicercaAI c : entry.getValue()) {
                stampaCandidato(c, "");
                for (CandidatoRicercaAI alternativa : c.getAlternative()) {
                    stampaCandidato(alternativa, "  ALTERNATIVA: ");
                }
            }
        }
    }

    private static void stampaCandidato(CandidatoRicercaAI c, String prefisso) {
        DocumentoAI d = c.getDocumento();
        String posizione = c.haRisultatiIbridi()
                ? String.valueOf(c.getMigliorePosizione()) : "-";
        String origine = c.haRisultatiIbridi() ? "IBRIDA" : "";
        if (c.haRiferimentiEspliciti()) {
            origine += " ESPLICITO";
        }
        if (c.haRiferimentiInferiti()) {
            origine += " INFERITO";
        }
        System.out.printf("%s%s | POS %s | RRF %.6f | %s | %s | %s%n",
                prefisso,
                d.getIdDocumento(),
                posizione,
                c.getMigliorScoreRrf(),
                origine.trim(),
                d.getData(),
                d.getTitolo().replaceAll("\\s+", " "));
        for (RisultatoArticoloAI articolo : c.getArticoli()) {
            System.out.println("  ARTICOLO: " + articolo.articoloRichiesto()
                    + " | ESITO: " + articolo.esito());
            for (ParteDocumentoAI parte : articolo.parti()) {
                System.out.println("    ID PARTE: " + parte.getIdParte()
                        + " | " + parte.getTitolo()
                        + " | CARATTERI: " + parte.getTesto().length());
            }
        }
    }

    private static void stampaStatistiche(RisultatoRetrievalAI r) {
        List<CandidatoRicercaAI> tutti = r.candidati().stream()
                .flatMap(c -> java.util.stream.Stream.concat(
                        java.util.stream.Stream.of(c),
                        c.getAlternative().stream()))
                .toList();
        System.out.println("\n========== STATISTICHE ==========");
        System.out.println("CANDIDATI PRIMA DEDUPLICAZIONE: " + r.candidatiPrimaDeduplicazione());
        System.out.println("CANDIDATI DOPO DEDUPLICAZIONE: " + r.candidati().size());
        System.out.println("VERSIONI ALTERNATIVE: "
                + r.candidati().stream().mapToInt(c -> c.getAlternative().size()).sum());
        System.out.println("DOCUMENTI DA RICERCA IBRIDA: "
                + tutti.stream().filter(CandidatoRicercaAI::haRisultatiIbridi).count());
        System.out.println("DOCUMENTI DA SOLA RICERCA DETERMINISTICA: "
                + tutti.stream().filter(c -> !c.haRisultatiIbridi()).count());
        System.out.println("DOCUMENTI CON RIFERIMENTI ESPLICITI: "
                + tutti.stream().filter(CandidatoRicercaAI::haRiferimentiEspliciti).count());
        System.out.println("DOCUMENTI CON RIFERIMENTI INFERITI: "
                + tutti.stream().filter(CandidatoRicercaAI::haRiferimentiInferiti).count());
        System.out.println("ARTICOLI RECUPERATI: "
                + tutti.stream().flatMap(c -> c.getArticoli().stream())
                        .mapToInt(a -> a.parti().size()).sum());
        System.out.println("\n========== PRESTAZIONI ==========");
        System.out.println("ANALISI AI: " + r.tempoAnalisi() + " ms");
        System.out.println("EMBEDDING: " + r.tempoEmbedding() + " ms");
        System.out.println("RICERCA IBRIDA: " + r.tempoRicercaIbrida() + " ms");
        System.out.println("RICERCA RIFERIMENTI E ARTICOLI: " + r.tempoRiferimenti() + " ms");
        System.out.println("CARICAMENTO METADATI: " + r.tempoMetadati() + " ms");
        System.out.println("DEDUPLICAZIONE: " + r.tempoDeduplicazione() + " ms");
        System.out.println("TEMPO COMPLESSIVO: " + r.tempoComplessivo() + " ms");
    }

    private static void verificaIntegrita(RisultatoRetrievalAI risultato) {
        Set<String> ids = new HashSet<>();
        if (risultato.candidati().isEmpty()) {
            throw new IllegalStateException("Nessun candidato recuperato");
        }
        for (CandidatoRicercaAI candidato : risultato.candidati()) {
            verificaCandidato(candidato, ids);
            for (CandidatoRicercaAI alternativa : candidato.getAlternative()) {
                verificaCandidato(alternativa, ids);
            }
        }
        if (ids.size() != risultato.candidatiPrimaDeduplicazione()) {
            throw new IllegalStateException("Perdita di candidati durante la deduplicazione");
        }
        for (RisultatoRiferimentoAI riferimento : risultato.risultatiRiferimenti()) {
            for (DocumentoAI documento : riferimento.documenti()) {
                if (!ids.contains(documento.getIdDocumento())) {
                    throw new IllegalStateException("Riferimento perso: " + documento.getIdDocumento());
                }
            }
        }
        System.out.println("\nINTEGRITA RETRIEVAL: SUPERATA");
    }

    private static void verificaCandidato(CandidatoRicercaAI candidato, Set<String> ids) {
        if (candidato.getDocumento() == null) {
            throw new IllegalStateException("Candidato senza metadati");
        }
        if (!ids.add(candidato.getIdDocumento())) {
            throw new IllegalStateException("Candidato duplicato: " + candidato.getIdDocumento());
        }
        if (!candidato.getIdDocumento().equals(candidato.getDocumento().getIdDocumento())) {
            throw new IllegalStateException("Metadati incoerenti");
        }
        if (!candidato.haRisultatiIbridi() && candidato.getRiferimenti().isEmpty()) {
            throw new IllegalStateException("Candidato senza provenienza");
        }
    }

    private static void verificaFontiAttese(int test, RisultatoRetrievalAI risultato) {
        List<String> attesi = switch (test) {
            case 0 ->
                List.of(
                "GIURISPRUDENZA:125599",
                "GIURISPRUDENZA:117700",
                "PRASSI:125604",
                "ARTICOLO_FOCUS:27579",
                "ARTICOLO_RIVISTA:28024");
            case 1 ->
                List.of("NORMATIVA:102274");
            case 2 ->
                List.of(
                "NORMATIVA:101965",
                "NORMATIVA:127709",
                "NORMATIVA:127812",
                "PRASSI:127818",
                "PRASSI:127868");
            default ->
                List.of();
        };
        List<CandidatoRicercaAI> tutti = risultato.candidati().stream()
                .flatMap(c -> java.util.stream.Stream.concat(
                        java.util.stream.Stream.of(c),
                        c.getAlternative().stream()))
                .toList();
        System.out.println("\n========== FONTI ATTESE ==========");
        for (String id : attesi) {
            CandidatoRicercaAI candidato = tutti.stream()
                    .filter(c -> id.equals(c.getIdDocumento()))
                    .findFirst().orElse(null);
            if (candidato == null) {
                System.out.println(id + " | ASSENTE");
            } else {
                System.out.println(id + " | PRESENTE"
                        + " | IBRIDA: " + candidato.haRisultatiIbridi()
                        + " | ESPLICITO: " + candidato.haRiferimentiEspliciti()
                        + " | INFERITO: " + candidato.haRiferimentiInferiti());
            }
        }
        if (test == 1) {
            boolean articoloTrovato = tutti.stream()
                    .filter(c -> "NORMATIVA:102274".equals(c.getIdDocumento()))
                    .filter(CandidatoRicercaAI::haRiferimentiEspliciti)
                    .flatMap(c -> c.getArticoli().stream())
                    .filter(a -> a.esito() == EsitoArticoloAI.TROVATO)
                    .flatMap(a -> a.parti().stream())
                    .anyMatch(p -> Integer.valueOf(102286).equals(p.getIdParte())
                            && p.getTesto() != null && !p.getTesto().isBlank());
            System.out.println("RECUPERO DETERMINISTICO ARTICOLO 12: "
                    + (articoloTrovato ? "SUPERATO" : "FALLITO"));
            if (!articoloTrovato) {
                throw new IllegalStateException("Articolo 12 non recuperato correttamente");
            }
        }
    }
}
