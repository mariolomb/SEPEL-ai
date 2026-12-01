package it.sepel.ai.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FusioneRrfAI {

    private static class Candidato {

        RisultatoRicercaAI vettoriale;
        RisultatoRicercaAI testuale;
        double score;
        double contributoVettoriale;
        double contributoTestuale;
    }

    public List<RisultatoRicercaAI> fondi(
            List<RisultatoRicercaAI> vettoriali,
            List<RisultatoRicercaAI> testuali,
            ConfigurazioneRicercaTipo configurazione) {
        Map<String, Candidato> candidati = new LinkedHashMap<>();
        for (RisultatoRicercaAI r : vettoriali) {
            Candidato c = candidati.computeIfAbsent(
                    r.chunk().getIdDocumento(), id -> new Candidato());
            if (c.vettoriale == null) {
                c.vettoriale = r;
                c.contributoVettoriale = configurazione.pesoVettoriale()
                        / (ConfigurazioneRicercaAI.RRF_K + r.posizione());
                c.score += c.contributoVettoriale;
            }
        }
        for (RisultatoRicercaAI r : testuali) {
            Candidato c = candidati.computeIfAbsent(
                    r.chunk().getIdDocumento(), id -> new Candidato());
            if (c.testuale == null) {
                c.testuale = r;
                c.contributoTestuale = configurazione.pesoBm25()
                        / (ConfigurazioneRicercaAI.RRF_K + r.posizione());
                c.score += c.contributoTestuale;
            }
        }
        List<Candidato> ordinati = candidati.values().stream()
                .sorted(Comparator.comparingDouble((Candidato c) -> c.score).reversed())
                .limit(configurazione.maxRisultati())
                .toList();
        List<RisultatoRicercaAI> risultati = new ArrayList<>();
        int posizione = 1;
        for (Candidato c : ordinati) {
            RisultatoRicercaAI migliore = scegliChunk(c);
            String canale = c.vettoriale != null && c.testuale != null
                    ? "RRF_VETTORIALE_BM25"
                    : c.vettoriale != null ? "RRF_VETTORIALE" : "RRF_BM25";
            risultati.add(new RisultatoRicercaAI(
                    migliore.chunk(), c.score, posizione++, canale));
        }
        return risultati;
    }

    private RisultatoRicercaAI scegliChunk(Candidato c) {
        if (c.vettoriale == null) {
            return c.testuale;
        }
        if (c.testuale == null) {
            return c.vettoriale;
        }
        return c.contributoVettoriale >= c.contributoTestuale
                ? c.vettoriale : c.testuale;
    }
}
