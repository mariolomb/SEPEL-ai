package it.sepel.ai.search;
public record ConfigurazioneRicercaTipo(
        String tipoContenuto,
        int maxRisultati,
        double pesoTemporale,
        double offsetAnni,
        double scalaAnni,
        double pesoVettoriale,
        double pesoBm25,
        Double similaritaMinima,
        String corrispondenzaTestuale) {
    public ConfigurazioneRicercaTipo(String tipoContenuto, int maxRisultati,
            double pesoTemporale, double offsetAnni, double scalaAnni,
            double pesoVettoriale, double pesoBm25) {
        this(tipoContenuto, maxRisultati, pesoTemporale, offsetAnni, scalaAnni,
                pesoVettoriale, pesoBm25, null, "40%");
    }
    public ConfigurazioneRicercaTipo {
        if (tipoContenuto == null || tipoContenuto.isBlank()
                || maxRisultati <= 0
                || !Double.isFinite(pesoTemporale)
                || pesoTemporale < 0 || pesoTemporale > 1
                || !Double.isFinite(offsetAnni) || offsetAnni < 0
                || !Double.isFinite(scalaAnni) || scalaAnni <= 0
                || !Double.isFinite(pesoVettoriale) || pesoVettoriale < 0
                || !Double.isFinite(pesoBm25) || pesoBm25 < 0
                || Math.abs(pesoVettoriale + pesoBm25 - 1.0) > 0.000001
                || (similaritaMinima != null && (!Double.isFinite(similaritaMinima)
                || similaritaMinima < 0.0 || similaritaMinima > 1.0))
                || !("40%".equals(corrispondenzaTestuale) || "100%".equals(corrispondenzaTestuale))) {
            throw new IllegalArgumentException("Configurazione ricerca non valida");
        }
    }
    public ConfigurazioneRicercaTipo conMaxRisultati(int max) {
        return new ConfigurazioneRicercaTipo(
                tipoContenuto, max, pesoTemporale,
                offsetAnni, scalaAnni, pesoVettoriale, pesoBm25,
                similaritaMinima, corrispondenzaTestuale);
    }
    public ConfigurazioneRicercaTipo conCriteriPortale(double soglia) {
        return new ConfigurazioneRicercaTipo(tipoContenuto, maxRisultati,
                pesoTemporale, offsetAnni, scalaAnni, pesoVettoriale,
                pesoBm25, soglia, "100%");
    }
}
