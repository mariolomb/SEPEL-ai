package it.sepel.ai.indexing.domain;

import java.util.ArrayList;
import java.util.List;

public class DocumentoAI {

    private String idDocumento;
    private Integer idContenuto;
    private String tipoContenuto;
    private String titolo;
    private String sottotitolo;
    private String autore;
    private String data;
    private String testo;
    private Integer versioneFormato = 1;
    private List<ClassificazioneAI> classificazioni = new ArrayList<>();
    private List<ParteDocumentoAI> parti = new ArrayList<>();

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

    public String getSottotitolo() {
        return sottotitolo;
    }

    public void setSottotitolo(String sottotitolo) {
        this.sottotitolo = sottotitolo;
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

    public String getTesto() {
        return testo;
    }

    public void setTesto(String testo) {
        this.testo = testo;
    }

    public Integer getVersioneFormato() {
        return versioneFormato;
    }

    public void setVersioneFormato(Integer versioneFormato) {
        this.versioneFormato = versioneFormato;
    }

    public List<ClassificazioneAI> getClassificazioni() {
        return classificazioni;
    }

    public void setClassificazioni(List<ClassificazioneAI> classificazioni) {
        this.classificazioni = classificazioni;
    }

    public List<ParteDocumentoAI> getParti() {
        return parti;
    }

    public void setParti(List<ParteDocumentoAI> parti) {
        this.parti = parti;
    }
}
