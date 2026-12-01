package it.sepel.ai.search;

import it.sepel.ai.indexing.domain.DocumentoAI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class CandidatoRicercaAI {

    private final String idDocumento;
    private DocumentoAI documento;
    private final List<RisultatoRicercaAI> risultatiIbridi = new ArrayList<>();
    private final List<RiferimentoGiuridicoAI> riferimenti = new ArrayList<>();
    private final List<RisultatoArticoloAI> articoli = new ArrayList<>();
    private final List<CandidatoRicercaAI> alternative = new ArrayList<>();

    public CandidatoRicercaAI(String idDocumento) {
        this.idDocumento = Objects.requireNonNull(idDocumento);
    }

    public String getIdDocumento() {
        return idDocumento;
    }

    public DocumentoAI getDocumento() {
        return documento;
    }

    public void setDocumento(DocumentoAI documento) {
        if (documento == null || !idDocumento.equals(documento.getIdDocumento())) {
            throw new IllegalArgumentException("Documento non coerente: " + idDocumento);
        }
        this.documento = documento;
    }

    public List<RisultatoRicercaAI> getRisultatiIbridi() {
        return List.copyOf(risultatiIbridi);
    }

    public List<RiferimentoGiuridicoAI> getRiferimenti() {
        return List.copyOf(riferimenti);
    }

    public List<RisultatoArticoloAI> getArticoli() {
        return List.copyOf(articoli);
    }

    public List<CandidatoRicercaAI> getAlternative() {
        return List.copyOf(alternative);
    }

    public void aggiungiRisultatoIbrido(RisultatoRicercaAI risultato) {
        risultatiIbridi.add(Objects.requireNonNull(risultato));
    }

    public void aggiungiRiferimento(RiferimentoGiuridicoAI riferimento) {
        if (!riferimenti.contains(riferimento)) {
            riferimenti.add(Objects.requireNonNull(riferimento));
        }
    }

    public void aggiungiArticolo(RisultatoArticoloAI articolo) {
        articoli.add(Objects.requireNonNull(articolo));
    }

    public void aggiungiAlternativa(CandidatoRicercaAI alternativa) {
        if (alternativa == null || idDocumento.equals(alternativa.getIdDocumento())) {
            throw new IllegalArgumentException("Alternativa non valida");
        }
        alternative.add(alternativa);
    }

    public boolean haRisultatiIbridi() {
        return !risultatiIbridi.isEmpty();
    }

    public boolean haRiferimentiEspliciti() {
        return riferimenti.stream().anyMatch(r
                -> r.origine() == OrigineRiferimentoAI.ESPLICITO);
    }

    public boolean haRiferimentiInferiti() {
        return riferimenti.stream().anyMatch(r
                -> r.origine() == OrigineRiferimentoAI.INFERITO);
    }

    public double getMigliorScoreRrf() {
        return risultatiIbridi.stream()
                .mapToDouble(RisultatoRicercaAI::score)
                .max()
                .orElse(0.0);
    }

    public int getMigliorePosizione() {
        return risultatiIbridi.stream()
                .mapToInt(RisultatoRicercaAI::posizione)
                .min()
                .orElse(Integer.MAX_VALUE);
    }
}
