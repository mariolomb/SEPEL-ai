package it.sepel.ai.mapper;

import it.sepel.ai.indexing.domain.RichiestaIndicizzazioneAI;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CodaIndicizzazioneAIMapper {

    List<RichiestaIndicizzazioneAI> caricaRichieste(
            @Param("limite") int limite);

    int prendiInCarico(
            @Param("idDocumento") String idDocumento,
            @Param("versione") long versione,
            @Param("token") String token);

    int completa(
            @Param("idDocumento") String idDocumento,
            @Param("versione") long versione,
            @Param("token") String token);

    int registraErrore(
            @Param("idDocumento") String idDocumento,
            @Param("versione") long versione,
            @Param("token") String token,
            @Param("errore") String errore,
            @Param("ritardoSecondi") int ritardoSecondi,
            @Param("maxTentativi") int maxTentativi);

    int recuperaInterrotte();
}
