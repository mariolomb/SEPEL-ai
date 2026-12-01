package it.sepel.ai.search;

import java.util.List;

public record RispostaGenerataAI(
        String testo,
        List<FonteContestoAI> fontiCitate,
        List<String> citazioniNonValide,
        int tokenInput,
        int tokenOutput,
        long tempoGenerazione) {

}
