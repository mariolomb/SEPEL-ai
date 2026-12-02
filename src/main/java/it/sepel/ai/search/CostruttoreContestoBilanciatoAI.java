package it.sepel.ai.search;
import it.sepel.ai.indexing.TokenizerAI;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.DocumentoChunk;
import it.sepel.ai.indexing.domain.ParteDocumentoAI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public class CostruttoreContestoBilanciatoAI extends CostruttoreContestoAI {
    private static final Logger log = LoggerFactory.getLogger(CostruttoreContestoBilanciatoAI.class);
    private static final int MAX_TOKEN = ConfigurazioneSelezioneAI.MAX_TOKEN_CONTESTO;
    private static final int RISERVA_TOKEN = 100;
    private static final int MAX_TOKEN_MEMORIA = 6000;
    private final CaricatoreDocumentiAI caricatore;
    private final TokenizerAI tokenizer;
    private record TestoFonte(String testo, String modalita) {
    }
    private record Materiale(
            FonteSelezionataAI selezione,
            DocumentoAI documento,
            TestoFonte preferito,
            TestoFonte estratto) {
    }
    private record Blocco(
            Materiale materiale,
            FonteContestoAI fonte,
            String testo) {
    }
    public CostruttoreContestoBilanciatoAI(
            CaricatoreDocumentiAI caricatore,
            TokenizerAI tokenizer) {
        super(caricatore, tokenizer);
        this.caricatore = Objects.requireNonNull(caricatore);
        this.tokenizer = Objects.requireNonNull(tokenizer);
    }
    @Override
    public ContestoRispostaAI costruisci(RisultatoRerankingAI selezione) throws Exception {
        return costruisci(selezione, List.of());
    }
    public ContestoRispostaAI costruisci(
            RisultatoRerankingAI selezione,
            List<FonteContestoAI> memoria) throws Exception {
        long start = System.currentTimeMillis();
        log.info("COSTRUTTORE CONTESTO BILANCIATO VERSIONE 3");
        Map<String, CandidatoRicercaAI> candidatiAttuali = new LinkedHashMap<>();
        for (CandidatoRicercaAI c : selezione.retrieval().candidati()) {
            candidatiAttuali.put(c.getIdDocumento(), c);
            for (CandidatoRicercaAI alternativa : c.getAlternative()) {
                candidatiAttuali.put(alternativa.getIdDocumento(), alternativa);
            }
        }
        List<FonteContestoAI> memoriaUtile = new ArrayList<>();
        if (memoria != null) {
            Set<String> visti = new LinkedHashSet<>();
            for (int i = memoria.size() - 1; i >= 0; i--) {
                FonteContestoAI f = memoria.get(i);
                if (f != null && f.idDocumento() != null
                        && f.testo() != null && !f.testo().isBlank()
                        && candidatiAttuali.containsKey(f.idDocumento())
                        && visti.add(f.idDocumento())) {
                    memoriaUtile.add(f);
                }
            }
        }
        List<String> avvertenze = costruisciAvvertenze(selezione.retrieval());
        List<Materiale> materiali = new ArrayList<>();
        for (FonteSelezionataAI f : selezione.fonti()) {
            DocumentoAI d = caricatore.carica(f.candidato().getIdDocumento());
            materiali.add(new Materiale(
                    f,
                    d,
                    recuperaPreferito(d, f.candidato()),
                    recuperaEstratti(f.candidato())));
        }
        List<Blocco> blocchi = new ArrayList<>();
        Set<String> inclusi = new LinkedHashSet<>();
        Map<String, Integer> utilizzatiPerTipo = new LinkedHashMap<>();
        int utilizzati = 0;
        for (Materiale m : materiali) {
            if (!m.selezione().riferimentoEsplicitoVerificato()) {
                continue;
            }
            int budget = MAX_TOKEN - RISERVA_TOKEN - utilizzati;
            Blocco blocco = preparaBlocco(m, "F" + (blocchi.size() + 1), budget);
            if (blocco != null) {
                blocchi.add(blocco);
                inclusi.add(m.documento().getIdDocumento());
                utilizzati += blocco.fonte().numeroToken();
                utilizzatiPerTipo.merge(
                        m.documento().getTipoContenuto(),
                        blocco.fonte().numeroToken(),
                        Integer::sum);
            }
        }
        int riservaMemoria = memoriaUtile.isEmpty() ? 0
                : Math.min(MAX_TOKEN_MEMORIA, Math.max(0, MAX_TOKEN - RISERVA_TOKEN - utilizzati));
        int limiteNuoveFonti = MAX_TOKEN - RISERVA_TOKEN - riservaMemoria;
        for (ConfigurazioneSelezioneAI.QuotaTipo quota : ConfigurazioneSelezioneAI.QUOTE) {
            List<Materiale> perTipo = materiali.stream()
                    .filter(m -> quota.tipoContenuto().equals(m.documento().getTipoContenuto()))
                    .filter(m -> !inclusi.contains(m.documento().getIdDocumento()))
                    .toList();
            int residuoTipo = Math.max(0,
                    quota.budgetToken() - utilizzatiPerTipo.getOrDefault(quota.tipoContenuto(), 0));
            for (int i = 0; i < perTipo.size(); i++) {
                Materiale m = perTipo.get(i);
                int budget = Math.min(
                        Math.min(budgetMassimoDocumento(m), residuoTipo / (perTipo.size() - i)),
                        limiteNuoveFonti - utilizzati);
                Blocco blocco = preparaBlocco(m, "F" + (blocchi.size() + 1), budget);
                if (blocco == null) {
                    continue;
                }
                blocchi.add(blocco);
                inclusi.add(m.documento().getIdDocumento());
                int token = blocco.fonte().numeroToken();
                utilizzati += token;
                residuoTipo -= token;
                utilizzatiPerTipo.merge(quota.tipoContenuto(), token, Integer::sum);
            }
        }
        int tokenMemoria = 0;
        Set<String> integratiMemoria = new LinkedHashSet<>();
        for (FonteContestoAI f : memoriaUtile) {
            int budget = Math.min(riservaMemoria - tokenMemoria,
                    MAX_TOKEN - RISERVA_TOKEN - utilizzati);
            if (budget <= 0) {
                break;
            }
            int indice = -1;
            for (int i = 0; i < blocchi.size(); i++) {
                if (blocchi.get(i).fonte().idDocumento().equals(f.idDocumento())) {
                    indice = i;
                    break;
                }
            }
            if (indice >= 0) {
                Blocco attuale = blocchi.get(indice);
                if (attuale.materiale().selezione().riferimentoEsplicitoVerificato()
                        || "INTEGRALE".equals(attuale.fonte().modalitaRecupero())
                        || attuale.fonte().testo().contains(f.testo().strip())) {
                    continue;
                }
                String testoUnito = attuale.fonte().testo() + "\\n\\n"
                        + "[ESTRATTO DOCUMENTALE DELLA CONVERSAZIONE PRECEDENTE]\\n"
                        + f.testo();
                Blocco unito = creaBlocco(attuale.materiale(), attuale.fonte().codice(),
                        new TestoFonte(testoUnito, "ESTRATTI"));
                int aggiunti = unito.fonte().numeroToken() - attuale.fonte().numeroToken();
                if (aggiunti > 0 && aggiunti <= budget) {
                    blocchi.set(indice, unito);
                    utilizzati += aggiunti;
                    tokenMemoria += aggiunti;
                    integratiMemoria.add(f.idDocumento());
                }
            } else {
                CandidatoRicercaAI candidato = candidatiAttuali.get(f.idDocumento());
                DocumentoAI documento = candidato.getDocumento();
                if (documento == null) {
                    continue;
                }
                FonteSelezionataAI fonteMemoria = new FonteSelezionataAI(
                        candidato, 0, f.ruolo(), "Fonte citata nella conversazione e ritrovata nella ricerca", false);
                TestoFonte testo = new TestoFonte(f.testo(), f.modalitaRecupero());
                Materiale materiale = new Materiale(fonteMemoria, documento, testo, testo);
                Blocco blocco = creaBlocco(materiale, "F" + (blocchi.size() + 1), testo);
                if (blocco.fonte().numeroToken() <= budget) {
                    blocchi.add(blocco);
                    inclusi.add(f.idDocumento());
                    integratiMemoria.add(f.idDocumento());
                    utilizzati += blocco.fonte().numeroToken();
                    tokenMemoria += blocco.fonte().numeroToken();
                }
            }
        }
        log.info("MEMORIA CONVERSAZIONALE | CANDIDATI [{}] | INTEGRATI [{}] | TOKEN [{}]",
                memoriaUtile.size(), integratiMemoria.size(), tokenMemoria);
        List<Materiale> ordinati = new ArrayList<>(materiali);
        ordinati.sort(Comparator.comparingInt(this::prioritaResiduo)
                .thenComparingInt(m -> m.selezione().candidato().getMigliorePosizione())
                .thenComparing(Comparator.comparingDouble(
                        (Materiale m) -> m.selezione().candidato().getMigliorScoreRrf()).reversed())
                .thenComparing(m -> m.documento().getIdDocumento()));
        for (Materiale m : ordinati) {
            if (integratiMemoria.contains(m.documento().getIdDocumento())) {
                continue;
            }
            int residuo = MAX_TOKEN - RISERVA_TOKEN - utilizzati;
            if (residuo <= 0) {
                break;
            }
            int indice = -1;
            for (int i = 0; i < blocchi.size(); i++) {
                if (blocchi.get(i).fonte().idDocumento().equals(m.documento().getIdDocumento())) {
                    indice = i;
                    break;
                }
            }
            if (indice < 0) {
                int budget = Math.min(budgetMassimoDocumento(m), residuo);
                Blocco blocco = preparaBlocco(m, "F" + (blocchi.size() + 1), budget);
                if (blocco != null) {
                    blocchi.add(blocco);
                    inclusi.add(m.documento().getIdDocumento());
                    utilizzati += blocco.fonte().numeroToken();
                }
            } else {
                Blocco precedente = blocchi.get(indice);
                if (!"ESTRATTI".equals(precedente.fonte().modalitaRecupero())
                        || m.preferito().testo().isBlank()) {
                    continue;
                }
                int vecchiToken = precedente.fonte().numeroToken();
                int budget = Math.min(budgetMassimoDocumento(m), vecchiToken + residuo);
                Blocco completo = creaBlocco(m, precedente.fonte().codice(), m.preferito());
                if (completo.fonte().numeroToken() <= budget
                        && completo.fonte().testo().contains(precedente.fonte().testo().strip())) {
                    blocchi.set(indice, completo);
                    utilizzati += completo.fonte().numeroToken() - vecchiToken;
                } else if (completo.fonte().numeroToken() <= budget
                        && "ARTICOLI".equals(m.preferito().modalita())) {
                    blocchi.set(indice, completo);
                    utilizzati += completo.fonte().numeroToken() - vecchiToken;
                }
            }
        }
        StringBuilder contesto = new StringBuilder();
        List<FonteContestoAI> fonti = new ArrayList<>();
        Set<String> idsFinali = new LinkedHashSet<>();
        for (Blocco blocco : blocchi) {
            if (tokenizer.contaToken(contesto.toString() + blocco.testo()) > MAX_TOKEN) {
                continue;
            }
            contesto.append(blocco.testo());
            fonti.add(blocco.fonte());
            idsFinali.add(blocco.fonte().idDocumento());
        }
        for (Materiale m : materiali) {
            if (m.selezione().riferimentoEsplicitoVerificato()
                    && !idsFinali.contains(m.documento().getIdDocumento())) {
                avvertenze.add("Fonte esplicita non inclusa: " + m.documento().getTitolo());
            }
        }
        for (Blocco b : blocchi) {
            if (idsFinali.contains(b.fonte().idDocumento())
                    && b.materiale().selezione().candidato().getArticoli().stream()
                            .anyMatch(a -> a.esito() == EsitoArticoloAI.TROVATO)
                    && !"ARTICOLI".equals(b.fonte().modalitaRecupero())
                    && !"INTEGRALE".equals(b.fonte().modalitaRecupero())) {
                avvertenze.add("Recupero integrale degli articoli non garantito: " + b.fonte().idDocumento());
            }
        }
        for (FonteContestoAI f : fonti) {
            log.info("FONTE [{}] | DOCUMENTO [{}] | MODALITA [{}] | TOKEN [{}]",
                    f.codice(), f.idDocumento(), f.modalitaRecupero(), f.numeroToken());
        }
        int esclusi = (int) materiali.stream()
                .filter(m -> !idsFinali.contains(m.documento().getIdDocumento()))
                .count();
        int token = tokenizer.contaToken(contesto.toString());
        long tempo = System.currentTimeMillis() - start;
        log.info("CONTESTO BILANCIATO | FONTI [{}] | ESCLUSE [{}] | TOKEN [{}] | TEMPO [{} ms]",
                fonti.size(), esclusi, token, tempo);
        return new ContestoRispostaAI(
                selezione.retrieval().analisi(),
                List.copyOf(fonti),
                List.copyOf(avvertenze),
                contesto.toString(),
                token,
                esclusi,
                tempo);
    }
    private int prioritaResiduo(Materiale m) {
        if (m.selezione().riferimentoEsplicitoVerificato()) {
            return 0;
        }
        if ("ARTICOLI".equals(m.preferito().modalita())
                && m.selezione().candidato().getArticoli().stream()
                        .anyMatch(a -> a.esito() == EsitoArticoloAI.TROVATO)) {
            return 1;
        }
        if ("QUESITO".equals(m.documento().getTipoContenuto())) {
            return 2;
        }
        return 3;
    }
    private int budgetMassimoDocumento(Materiale m) {
        if (m.selezione().riferimentoEsplicitoVerificato()) {
            return MAX_TOKEN;
        }
        return switch (m.documento().getTipoContenuto()) {
            case "NORMATIVA" ->
                8000;
            case "GIURISPRUDENZA" ->
                6000;
            case "PRASSI" ->
                4000;
            case "ARTICOLO_RIVISTA", "ARTICOLO_FOCUS" ->
                4000;
            case "QUESITO" ->
                MAX_TOKEN;
            case "CORSO", "MODULO_GEMO" ->
                1000;
            default ->
                2000;
        };
    }
    private Blocco preparaBlocco(Materiale m, String codice, int budget) {
        if (budget < 100) {
            return null;
        }
        TestoFonte preferito = m.preferito();
        TestoFonte estratto = m.estratto();
        if (!preferito.testo().isBlank()) {
            Blocco blocco = creaBlocco(m, codice, preferito);
            if (blocco.fonte().numeroToken() <= budget) {
                return blocco;
            }
        }
        if ("QUESITO".equals(m.documento().getTipoContenuto())) {
            return null;
        }
        if (m.selezione().riferimentoEsplicitoVerificato()
                && "ARTICOLI".equals(preferito.modalita())) {
            return null;
        }
        if (!estratto.testo().isBlank()) {
            Blocco blocco = creaBlocco(m, codice, estratto);
            if (blocco.fonte().numeroToken() <= budget) {
                return blocco;
            }
        }
        String testo = !estratto.testo().isBlank()
                ? estratto.testo() : preferito.testo();
        if (testo.isBlank()) {
            return null;
        }
        int tokenIntestazione = creaBlocco(m, codice,
                new TestoFonte("", "ESTRATTI")).fonte().numeroToken();
        int budgetTesto = budget - tokenIntestazione - 10;
        if (budgetTesto < 100) {
            return null;
        }
        while (budgetTesto >= 100) {
            String parziale = limitaToken(testo, budgetTesto);
            Blocco blocco = creaBlocco(m, codice,
                    new TestoFonte(parziale, "ESTRATTI"));
            if (blocco.fonte().numeroToken() <= budget) {
                return blocco;
            }
            budgetTesto -= 20;
        }
        return null;
    }
    private TestoFonte recuperaPreferito(
            DocumentoAI documento,
            CandidatoRicercaAI candidato) {
        if ("NORMATIVA".equals(documento.getTipoContenuto())) {
            Map<Integer, ParteDocumentoAI> parti = new LinkedHashMap<>();
            for (RisultatoArticoloAI articolo : candidato.getArticoli()) {
                if (articolo.esito() == EsitoArticoloAI.TROVATO) {
                    for (ParteDocumentoAI parte : articolo.parti()) {
                        parti.putIfAbsent(parte.getIdParte(), parte);
                    }
                }
            }
            if (parti.isEmpty()) {
                for (RisultatoRicercaAI risultato : candidato.getRisultatiIbridi()) {
                    Integer idParte = risultato.chunk().getIdParte();
                    if (idParte == null || documento.getParti() == null) {
                        continue;
                    }
                    for (ParteDocumentoAI parte : documento.getParti()) {
                        if (idParte.equals(parte.getIdParte())) {
                            parti.putIfAbsent(idParte, parte);
                        }
                    }
                }
            }
            if (!parti.isEmpty()) {
                StringBuilder testo = new StringBuilder();
                for (ParteDocumentoAI parte : parti.values()) {
                    aggiungiParte(testo, parte);
                }
                if (!testo.toString().isBlank()) {
                    return new TestoFonte(testo.toString(), "ARTICOLI");
                }
            }
        }
        StringBuilder testo = new StringBuilder();
        if (documento.getTesto() != null && !documento.getTesto().isBlank()) {
            testo.append(documento.getTesto()).append("\n\n");
        }
        if (documento.getParti() != null) {
            for (ParteDocumentoAI parte : documento.getParti()) {
                aggiungiParte(testo, parte);
            }
        }
        return new TestoFonte(testo.toString(), "INTEGRALE");
    }
    private TestoFonte recuperaEstratti(CandidatoRicercaAI candidato) {
        StringBuilder testo = new StringBuilder();
        Set<Integer> parti = new LinkedHashSet<>();
        Set<String> chunks = new LinkedHashSet<>();
        for (RisultatoArticoloAI articolo : candidato.getArticoli()) {
            if (articolo.esito() != EsitoArticoloAI.TROVATO) {
                continue;
            }
            for (ParteDocumentoAI parte : articolo.parti()) {
                if (parti.add(parte.getIdParte())) {
                    aggiungiParte(testo, parte);
                }
            }
        }
        for (RisultatoRicercaAI r : candidato.getRisultatiIbridi()) {
            DocumentoChunk chunk = r.chunk();
            if (!chunks.add(chunk.getId())) {
                continue;
            }
            if (chunk.getIdParte() != null && parti.contains(chunk.getIdParte())) {
                continue;
            }
            if (chunk.getTestoChunk() == null || chunk.getTestoChunk().isBlank()) {
                continue;
            }
            if (chunk.getTitoloParte() != null) {
                testo.append(chunk.getTitoloParte()).append("\n\n");
            }
            testo.append(chunk.getTestoChunk()).append("\n\n");
        }
        return new TestoFonte(testo.toString(), "ESTRATTI");
    }
    private void aggiungiParte(StringBuilder testo, ParteDocumentoAI parte) {
        if (parte.getTesto() == null || parte.getTesto().isBlank()) {
            return;
        }
        if (parte.getTitolo() != null) {
            testo.append(parte.getTitolo()).append("\n\n");
        }
        testo.append(parte.getTesto()).append("\n\n");
    }
    private String limitaToken(String testo, int limite) {
        if (tokenizer.contaToken(testo) <= limite) {
            return testo;
        }
        String suffisso = "\n[ESTRATTO PARZIALE]";
        int inizio = 0;
        int fine = testo.length();
        while (inizio < fine) {
            int medio = (inizio + fine + 1) / 2;
            if (tokenizer.contaToken(testo.substring(0, medio) + suffisso) <= limite) {
                inizio = medio;
            } else {
                fine = medio - 1;
            }
        }
        while (inizio > 0) {
            if (!Character.isHighSurrogate(testo.charAt(inizio - 1))
                    && tokenizer.contaToken(testo.substring(0, inizio) + suffisso) <= limite) {
                break;
            }
            inizio--;
        }
        return testo.substring(0, inizio) + suffisso;
    }
    private Blocco creaBlocco(
            Materiale m,
            String codice,
            TestoFonte testo) {
        DocumentoAI d = m.documento();
        String blocco = "\n========== FONTE [" + codice + "] ==========\n"
                + "ID DOCUMENTO: " + d.getIdDocumento() + "\n"
                + "TIPOLOGIA: " + d.getTipoContenuto() + "\n"
                + "TITOLO: " + d.getTitolo() + "\n"
                + "DATA: " + d.getData() + "\n"
                + "AUTORE: " + d.getAutore() + "\n"
                + "RUOLO INDICATIVO: " + m.selezione().ruolo() + "\n"
                + "MODALITA RECUPERO: " + testo.modalita() + "\n"
                + "TESTO:\n" + testo.testo()
                + "\n========== FINE FONTE [" + codice + "] ==========\n";
        FonteContestoAI fonte = new FonteContestoAI(
                codice,
                d.getIdDocumento(),
                d.getIdContenuto(),
                d.getTipoContenuto(),
                d.getTitolo(),
                d.getData(),
                testo.testo(),
                testo.modalita(),
                m.selezione().pertinenza(),
                m.selezione().ruolo(),
                tokenizer.contaToken(blocco));
        return new Blocco(m, fonte, blocco);
    }
    private List<String> costruisciAvvertenze(RisultatoRetrievalAI retrieval) {
        List<String> avvertenze = new ArrayList<>();
        for (RisultatoRiferimentoAI r : retrieval.risultatiRiferimenti()) {
            if (r.riferimento().origine() == OrigineRiferimentoAI.ESPLICITO
                    && r.esito() != EsitoRiferimentoAI.UNIVOCO) {
                avvertenze.add("Riferimento esplicito: "
                        + r.riferimento().riferimentoOriginale()
                        + " - Esito: " + r.esito());
            }
        }
        for (CandidatoRicercaAI c : retrieval.candidati()) {
            List<CandidatoRicercaAI> versioni = new ArrayList<>();
            versioni.add(c);
            versioni.addAll(c.getAlternative());
            for (CandidatoRicercaAI versione : versioni) {
                if (!versione.haRiferimentiEspliciti()) {
                    continue;
                }
                for (RisultatoArticoloAI articolo : versione.getArticoli()) {
                    if (articolo.esito() != EsitoArticoloAI.TROVATO) {
                        avvertenze.add("Articolo " + articolo.articoloRichiesto()
                                + " del documento " + versione.getIdDocumento()
                                + " - Esito: " + articolo.esito());
                    }
                }
            }
        }
        return avvertenze;
    }
}
