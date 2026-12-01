package it.sepel.ai.search;

import co.elastic.clients.elasticsearch._types.query_dsl.FunctionBoostMode;
import co.elastic.clients.elasticsearch._types.query_dsl.FunctionScore;
import co.elastic.clients.elasticsearch._types.query_dsl.FunctionScoreMode;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import java.util.ArrayList;
import java.util.List;

public final class BoostClassificazioneAI {

    private BoostClassificazioneAI() {
    }

    public static Query applica(Query queryBase, List<ClassificazioneDomandaAI> classificazioni) {
        if (classificazioni == null || classificazioni.isEmpty()) {
            return queryBase;
        }

        if (classificazioni == null || classificazioni.isEmpty()) {
            return queryBase;
        }
        List<FunctionScore> funzioni = new ArrayList<>();
        funzioni.add(FunctionScore.of(f -> f
                .filter(q -> q.matchAll(m -> m))
                .weight(1.0)));
        for (ClassificazioneDomandaAI c : classificazioni) {
            if (c == null || c.idMateria() == null) {
                continue;
            }
            funzioni.add(creaFunzione(
                    c.idMateria(), null, null,
                    ConfigurazioneRicercaAI.BOOST_MATERIA));
            if (c.idArgomento() != null) {
                funzioni.add(creaFunzione(
                        c.idMateria(), c.idArgomento(), null,
                        ConfigurazioneRicercaAI.BOOST_ARGOMENTO));
            }
            if (c.idArgomento() != null && c.idOggetto() != null) {
                funzioni.add(creaFunzione(
                        c.idMateria(), c.idArgomento(), c.idOggetto(),
                        ConfigurazioneRicercaAI.BOOST_OGGETTO));
            }
        }
        return Query.of(q -> q.functionScore(fs -> fs
                .query(queryBase)
                .functions(funzioni)
                .scoreMode(FunctionScoreMode.Max)
                .boostMode(FunctionBoostMode.Multiply)));
    }

    private static FunctionScore creaFunzione(Integer idMateria,
            Integer idArgomento, Integer idOggetto, double peso) {
        List<Query> filtri = new ArrayList<>();
        filtri.add(Query.of(q -> q.term(t -> t
                .field("classificazioni.idMateria")
                .value(idMateria.longValue()))));
        if (idArgomento != null) {
            filtri.add(Query.of(q -> q.term(t -> t
                    .field("classificazioni.idArgomento")
                    .value(idArgomento.longValue()))));
        }
        if (idOggetto != null) {
            filtri.add(Query.of(q -> q.term(t -> t
                    .field("classificazioni.idOggetto")
                    .value(idOggetto.longValue()))));
        }
        return FunctionScore.of(f -> f
                .filter(q -> q.nested(n -> n
                        .path("classificazioni")
                        .query(nq -> nq.bool(b -> b.filter(filtri)))))
                .weight(peso));
    }
}
