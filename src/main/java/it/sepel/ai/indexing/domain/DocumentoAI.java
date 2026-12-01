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
    private Integer idNaturaAtto;
    private String naturaAtto;
    private String numeroAtto;
    private String numeroAttoNormalizzato;
    private List<String> aliasNumeroAtto;
    private Integer annoAtto;
    private Integer idOrgano;
    private String organo;
    private Integer idRegione;
    private String protocollo;
    private String protocolloNormalizzato;
    private String numeroGU;
    private String dataGU;

    public Integer getIdNaturaAtto() {
        return idNaturaAtto;
    }

    public void setIdNaturaAtto(Integer idNaturaAtto) {
        this.idNaturaAtto = idNaturaAtto;
    }

    public String getNaturaAtto() {
        return naturaAtto;
    }

    public void setNaturaAtto(String naturaAtto) {
        this.naturaAtto = naturaAtto;
    }

    public String getNumeroAtto() {
        return numeroAtto;
    }

    public void setNumeroAtto(String numeroAtto) {
        this.numeroAtto = numeroAtto;
    }

    public String getNumeroAttoNormalizzato() {
        return numeroAttoNormalizzato;
    }

    public void setNumeroAttoNormalizzato(String numeroAttoNormalizzato) {
        this.numeroAttoNormalizzato = numeroAttoNormalizzato;
    }

    public List<String> getAliasNumeroAtto() {
        return aliasNumeroAtto;
    }

    public void setAliasNumeroAtto(List<String> aliasNumeroAtto) {
        this.aliasNumeroAtto = aliasNumeroAtto;
    }

    public Integer getAnnoAtto() {
        return annoAtto;
    }

    public void setAnnoAtto(Integer annoAtto) {
        this.annoAtto = annoAtto;
    }

    public Integer getIdOrgano() {
        return idOrgano;
    }

    public void setIdOrgano(Integer idOrgano) {
        this.idOrgano = idOrgano;
    }

    public String getOrgano() {
        return organo;
    }

    public void setOrgano(String organo) {
        this.organo = organo;
    }

    public Integer getIdRegione() {
        return idRegione;
    }

    public void setIdRegione(Integer idRegione) {
        this.idRegione = idRegione;
    }

    public String getProtocollo() {
        return protocollo;
    }

    public void setProtocollo(String protocollo) {
        this.protocollo = protocollo;
    }

    public String getProtocolloNormalizzato() {
        return protocolloNormalizzato;
    }

    public void setProtocolloNormalizzato(String protocolloNormalizzato) {
        this.protocolloNormalizzato = protocolloNormalizzato;
    }

    public String getNumeroGU() {
        return numeroGU;
    }

    public void setNumeroGU(String numeroGU) {
        this.numeroGU = numeroGU;
    }

    public String getDataGU() {
        return dataGU;
    }

    public void setDataGU(String dataGU) {
        this.dataGU = dataGU;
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
