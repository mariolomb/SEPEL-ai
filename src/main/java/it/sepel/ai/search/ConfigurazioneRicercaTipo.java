package it.sepel.ai.search;

public record ConfigurazioneRicercaTipo(
        String tipoContenuto,
        int maxRisultati,
        double pesoTemporale,
        double offsetAnni,
        double scalaAnni,
        double pesoVettoriale,
        double pesoBm25) {

    public ConfigurazioneRicercaTipo {
        if (tipoContenuto == null || tipoContenuto.isBlank()
                || maxRisultati <= 0
                || !Double.isFinite(pesoTemporale)
                || pesoTemporale < 0 || pesoTemporale > 1
                || !Double.isFinite(offsetAnni) || offsetAnni < 0
                || !Double.isFinite(scalaAnni) || scalaAnni <= 0
                || !Double.isFinite(pesoVettoriale) || pesoVettoriale < 0
                || !Double.isFinite(pesoBm25) || pesoBm25 < 0
                || Math.abs(pesoVettoriale + pesoBm25 - 1.0) > 0.000001) {
            throw new IllegalArgumentException("Configurazione ricerca non valida");
        }
    }

    public ConfigurazioneRicercaTipo conMaxRisultati(int max) {
        return new ConfigurazioneRicercaTipo(
                tipoContenuto, max, pesoTemporale,
                offsetAnni, scalaAnni, pesoVettoriale, pesoBm25);
    }
}
