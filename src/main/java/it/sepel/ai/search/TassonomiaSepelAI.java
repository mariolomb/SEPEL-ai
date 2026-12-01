package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.ClassificazioneAI;
import it.sepel.ai.mapper.ApplicationMapper;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


public class TassonomiaSepelAI {

    private static final Logger log = LoggerFactory.getLogger(TassonomiaSepelAI.class);
    private final ApplicationMapper mapper;
    private volatile SnapshotTassonomia snapshot;

    private record SnapshotTassonomia(
            String prompt,
            Set<ClassificazioneDomandaAI> classificazioni,
            int numeroMaterie,
            int numeroArgomenti,
            int numeroOggetti) {

    }

    public TassonomiaSepelAI(ApplicationMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper);
    }

    public synchronized void caricaTassonomia() {
        List<ClassificazioneAI> righe = mapper.loadTassonomiaAI();
        if (righe == null || righe.isEmpty()) {
            throw new IllegalStateException("Tassonomia SEPEL vuota");
        }
        Set<ClassificazioneDomandaAI> classificazioni = new HashSet<>();
        Set<Integer> materie = new HashSet<>();
        Set<Integer> argomenti = new HashSet<>();
        Set<Integer> oggetti = new HashSet<>();
        StringBuilder prompt = new StringBuilder();
        for (ClassificazioneAI r : righe) {
            Integer idMateria = r.getIdMateria();
            Integer idArgomento = r.getIdArgomento();
            Integer idOggetto = r.getIdOggetto();
            if (idMateria == null) {
                throw new IllegalStateException("Materia priva di identificativo");
            }
            ClassificazioneDomandaAI materia = new ClassificazioneDomandaAI(idMateria, null, null);
            if (classificazioni.add(materia)) {
                materie.add(idMateria);
                prompt.append("M ").append(idMateria).append(" ")
                        .append(normalizzaDescrizione(r.getMateria())).append("\n");
            }
            if (idArgomento != null) {
                ClassificazioneDomandaAI argomento = new ClassificazioneDomandaAI(idMateria, idArgomento, null);
                if (classificazioni.add(argomento)) {
                    argomenti.add(idArgomento);
                    prompt.append("  A ").append(idArgomento).append(" ")
                            .append(normalizzaDescrizione(r.getArgomento())).append("\n");
                }
            }
            if (idOggetto != null) {
                if (idArgomento == null) {
                    throw new IllegalStateException("Oggetto privo di argomento: " + idOggetto);
                }
                ClassificazioneDomandaAI oggetto = new ClassificazioneDomandaAI(idMateria, idArgomento, idOggetto);
                if (classificazioni.add(oggetto)) {
                    oggetti.add(idOggetto);
                    prompt.append("    O ").append(idOggetto).append(" ")
                            .append(normalizzaDescrizione(r.getOggetto())).append("\n");
                }
            }
        }
        snapshot = new SnapshotTassonomia(
                prompt.toString(),
                Set.copyOf(classificazioni),
                materie.size(),
                argomenti.size(),
                oggetti.size());
        log.info("TASSONOMIA SEPEL | materie [{}] | argomenti [{}] | oggetti [{}] | caratteri [{}]",
                snapshot.numeroMaterie(),
                snapshot.numeroArgomenti(),
                snapshot.numeroOggetti(),
                snapshot.prompt().length());
    }

    private String normalizzaDescrizione(String descrizione) {
        if (descrizione == null || descrizione.isBlank()) {
            throw new IllegalStateException("Descrizione tassonomia assente");
        }
        return descrizione.replaceAll("\\s+", " ").trim();
    }

    private SnapshotTassonomia getSnapshot() {
        SnapshotTassonomia s = snapshot;
        if (s == null) {
            throw new IllegalStateException("Tassonomia SEPEL non caricata");
        }
        return s;
    }

    public String getPromptTassonomia() {
        return getSnapshot().prompt();
    }

    public boolean isValida(ClassificazioneDomandaAI classificazione) {
        return classificazione != null
                && getSnapshot().classificazioni().contains(classificazione);
    }

    public List<ClassificazioneDomandaAI> validaClassificazioni(List<ClassificazioneDomandaAI> classificazioni) {
        if (classificazioni == null || classificazioni.isEmpty()) {
            return List.of();
        }
        SnapshotTassonomia s = getSnapshot();
        return classificazioni.stream()
                .filter(Objects::nonNull)
                .filter(c -> {
                    boolean valida = s.classificazioni().contains(c);
                    if (!valida) {
                        log.warn("Classificazione AI non valida: {}", c);
                    }
                    return valida;
                })
                .distinct()
                .toList();
    }

    public int getNumeroMaterie() {
        return getSnapshot().numeroMaterie();
    }

    public int getNumeroArgomenti() {
        return getSnapshot().numeroArgomenti();
    }

    public int getNumeroOggetti() {
        return getSnapshot().numeroOggetti();
    }
}
