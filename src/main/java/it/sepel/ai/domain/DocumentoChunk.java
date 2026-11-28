package it.sepel.ai.indexing.domain;

import java.util.ArrayList;
import java.util.List;

public class DocumentoChunk {

    private String id;
    private String idDocumento;
    private Integer idContenuto;
    private String tipoContenuto;
    private String titolo;
    private String autore;
    private String data;
    private Integer numeroChunk;
    private Integer totaleChunk;
    private Integer idParte;
    private Integer numeroParte;
    private String titoloParte;
    private String tipoParte;
    private String testoChunk;
    private Integer numeroToken;
    private String modelloEmbedding;
    private Integer versioneChunking;
    private List<ClassificazioneAI> classificazioni = new ArrayList<>();
    private List<Integer> idMaterie = new ArrayList<>();
    private List<Integer> idArgomenti = new ArrayList<>();
    private List<Integer> idOggetti = new ArrayList<>();
    private List<Double> embedding;
    private Long dataIndicizzazione;
    private Integer offsetInizio;
    private Integer offsetFine;

    public Integer getOffsetInizio() {
        return offsetInizio;
    }

    public void setOffsetInizio(Integer offsetInizio) {
        this.offsetInizio = offsetInizio;
    }

    public Integer getOffsetFine() {
        return offsetFine;
    }

    public void setOffsetFine(Integer offsetFine) {
        this.offsetFine = offsetFine;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getIdDocumento() {
        return idDocumento;
    }

    public void setIdDocumento(String idDocumento) {
        this.idDocumento = idDocumento;
    }

    public Integer getIdContenuto() {
        return idContenuto;
    }

    public void setIdContenuto(Integer idContenuto) {
        this.idContenuto = idContenuto;
    }

    public String getTipoContenuto() {
        return tipoContenuto;
    }

    public void setTipoContenuto(String tipoContenuto) {
        this.tipoContenuto = tipoContenuto;
    }

    public String getTitolo() {
        return titolo;
    }

    public void setTitolo(String titolo) {
        this.titolo = titolo;
    }

    public String getAutore() {
        return autore;
    }

    public void setAutore(String autore) {
        this.autore = autore;
    }

    public String getData() {
        return data;
    }

    public void setData(String data) {
        this.data = data;
    }

    public Integer getNumeroChunk() {
        return numeroChunk;
    }

    public void setNumeroChunk(Integer numeroChunk) {
        this.numeroChunk = numeroChunk;
    }

    public Integer getTotaleChunk() {
        return totaleChunk;
    }

    public void setTotaleChunk(Integer totaleChunk) {
        this.totaleChunk = totaleChunk;
    }

    public Integer getIdParte() {
        return idParte;
    }

    public void setIdParte(Integer idParte) {
        this.idParte = idParte;
    }

    public Integer getNumeroParte() {
        return numeroParte;
    }

    public void setNumeroParte(Integer numeroParte) {
        this.numeroParte = numeroParte;
    }

    public String getTitoloParte() {
        return titoloParte;
    }

    public void setTitoloParte(String titoloParte) {
        this.titoloParte = titoloParte;
    }

    public String getTipoParte() {
        return tipoParte;
    }

    public void setTipoParte(String tipoParte) {
        this.tipoParte = tipoParte;
    }

    public String getTestoChunk() {
        return testoChunk;
    }

    public void setTestoChunk(String testoChunk) {
        this.testoChunk = testoChunk;
    }

    public Integer getNumeroToken() {
        return numeroToken;
    }

    public void setNumeroToken(Integer numeroToken) {
        this.numeroToken = numeroToken;
    }

    public String getModelloEmbedding() {
        return modelloEmbedding;
    }

    public void setModelloEmbedding(String modelloEmbedding) {
        this.modelloEmbedding = modelloEmbedding;
    }

    public Integer getVersioneChunking() {
        return versioneChunking;
    }

    public void setVersioneChunking(Integer versioneChunking) {
        this.versioneChunking = versioneChunking;
    }

    public List<ClassificazioneAI> getClassificazioni() {
        return classificazioni;
    }

    public void setClassificazioni(List<ClassificazioneAI> classificazioni) {
        this.classificazioni = classificazioni;
    }

    public List<Integer> getIdMaterie() {
        return idMaterie;
    }

    public void setIdMaterie(List<Integer> idMaterie) {
        this.idMaterie = idMaterie;
    }

    public List<Integer> getIdArgomenti() {
        return idArgomenti;
    }

    public void setIdArgomenti(List<Integer> idArgomenti) {
        this.idArgomenti = idArgomenti;
    }

    public List<Integer> getIdOggetti() {
        return idOggetti;
    }

    public void setIdOggetti(List<Integer> idOggetti) {
        this.idOggetti = idOggetti;
    }

    public List<Double> getEmbedding() {
        return embedding;
    }

    public void setEmbedding(List<Double> embedding) {
        this.embedding = embedding;
    }

    public Long getDataIndicizzazione() {
        return dataIndicizzazione;
    }

    public void setDataIndicizzazione(Long dataIndicizzazione) {
        this.dataIndicizzazione = dataIndicizzazione;
    }
}
