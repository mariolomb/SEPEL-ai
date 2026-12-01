package it.sepel.ai.search;

import java.util.List;

public final class ConfigurazioneRicercaAI {

    private ConfigurazioneRicercaAI() {
    }
    public static final int RRF_K = 60;
    public static final int MOLTIPLICATORE_CANDIDATI = 3;
    public static final double FATTORE_DATA_ASSENTE = 0.5;
    public static final double BOOST_MATERIA = 1.05;
    public static final double BOOST_ARGOMENTO = 1.15;
    public static final double BOOST_OGGETTO = 1.20;

    public static final List<ConfigurazioneRicercaTipo> TIPOLOGIE = List.of(
            new ConfigurazioneRicercaTipo("NORMATIVA", 10, 0.15, 3, 15, 0.50, 0.50),
            new ConfigurazioneRicercaTipo("GIURISPRUDENZA", 20, 0.15, 2, 7, 0.65, 0.35),
            new ConfigurazioneRicercaTipo("PRASSI", 15, 0.25, 2, 5, 0.60, 0.40),
            new ConfigurazioneRicercaTipo("ARTICOLO_RIVISTA", 20, 0.25, 2, 5, 0.70, 0.30),
            new ConfigurazioneRicercaTipo("ARTICOLO_FOCUS", 20, 0.20, 2, 5, 0.70, 0.30),
            new ConfigurazioneRicercaTipo("QUESITO", 30, 0.40, 1, 3, 0.80, 0.20),
            new ConfigurazioneRicercaTipo("CORSO", 5, 0.25, 1, 4, 0.70, 0.30),
            new ConfigurazioneRicercaTipo("MODULO_GEMO", 5, 0.10, 2, 5, 0.50, 0.50)
    );
}
