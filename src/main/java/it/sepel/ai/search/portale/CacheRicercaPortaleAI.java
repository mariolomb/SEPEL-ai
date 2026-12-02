package it.sepel.ai.search.portale;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class CacheRicercaPortaleAI {

    private static final int MAX_RICERCHE = 100;
    private static final long DURATA_MS = 15 * 60 * 1000L;
    private final Map<Chiave, Voce> cache = new LinkedHashMap<>(16, 0.75f, true);

    public record Chiave(
            String term,
            String queryType,
            String ambitoAccesso) {

    }

    public record Documento(
            String idDocumento,
            String data,
            double score) {

    }

    public record Ricerca(
            Map<String, List<Documento>> risultati,
            Map<String, Long> conteggi,
            boolean risultatiLimitati) {

    }

    private record Voce(
            Ricerca ricerca,
            long scadenza) {

    }

    public synchronized Optional<Ricerca> get(Chiave chiave) {
        Voce voce = cache.get(chiave);
        if (voce == null) {
            return Optional.empty();
        }
        if (System.currentTimeMillis() >= voce.scadenza()) {
            cache.remove(chiave);
            return Optional.empty();
        }
        return Optional.of(voce.ricerca());
    }

    public synchronized void put(Chiave chiave, Ricerca ricerca) {
        long now = System.currentTimeMillis();
        cache.entrySet().removeIf(e -> e.getValue().scadenza() <= now);
        cache.put(chiave, new Voce(ricerca, now + DURATA_MS));
        while (cache.size() > MAX_RICERCHE) {
            cache.remove(cache.keySet().iterator().next());
        }
    }

    public synchronized void invalidaTutto() {
        cache.clear();
    }

    public synchronized int size() {
        return cache.size();
    }
}
