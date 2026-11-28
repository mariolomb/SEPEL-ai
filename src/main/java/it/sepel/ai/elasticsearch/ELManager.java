package it.sepel.ai.elasticsearch;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.DeleteByQueryRequest;
import co.elastic.clients.elasticsearch.core.DeleteByQueryResponse;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import com.fasterxml.jackson.databind.ObjectMapper;
import it.sepel.ai.AppException;
import it.sepel.ai.domain.Contenuto;
import it.sepel.ai.domain.ELSearch;
import it.sepel.ai.logic.Manager;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ELManager {

    private static final String SEARCH_FIELD = "testo";
    private static final String INDEX_NAME = "sepel_ai";

    private static final Logger log = LoggerFactory.getLogger(ELManager.class);

    @Autowired
    private DocumentRepository documentRepository;
    private final ElasticsearchClient elasticsearchClient;

    public ELManager(ElasticsearchClient elasticsearchClient) {
        this.elasticsearchClient = elasticsearchClient;
    }

    public void saveContenuto(Contenuto c) {
        documentRepository.save(c);
    }

    public void deleteContenuto(String id) throws Exception {
        String queryJson = """
             {
               "query": {
                 "bool": {
                   "must": [
                     { "term": { "id": "%s" } }
                   ]
                 }
               }
             }
        """;
        queryJson = queryJson.formatted(id);
        DeleteByQueryRequest.Builder builder = new DeleteByQueryRequest.Builder();
        builder.index(INDEX_NAME);
        builder.withJson(new ByteArrayInputStream(queryJson.getBytes()));
        DeleteByQueryRequest deleteByQueryRequest = builder.build();

        DeleteByQueryResponse response = elasticsearchClient.deleteByQuery(deleteByQueryRequest);
        log.info("Eliminati contenuti [" + response.deleted() + "]");
    }

    public void deleteContenuto(Integer idContenuto, String tipoContenuto) throws Exception {
        String queryJson = """
        {
          "query": {
            "bool": {
              "filter": [
                { "term": { "idContenuto": %d } },
                { "term": { "tipoContenuto": "%s" } }
              ]
            }
          }
        }
        """.formatted(idContenuto, tipoContenuto);
        DeleteByQueryRequest.Builder builder = new DeleteByQueryRequest.Builder();
        builder.index(INDEX_NAME);
        builder.refresh(true);
        builder.withJson(new ByteArrayInputStream(queryJson.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        DeleteByQueryResponse response = elasticsearchClient.deleteByQuery(builder.build());
        if (response.failures() != null && !response.failures().isEmpty()) {
            throw new IllegalStateException("Errore cancellazione Elasticsearch: " + response.failures());
        }
        log.info("Eliminati [" + response.deleted() + "] documenti per idContenuto [" + idContenuto + "] tipoContenuto [" + tipoContenuto + "]");
    }

    public Contenuto loadContenutoFromELById(String id) throws Exception {
        String queryJson = """
             {
               "query": {
                 "term": {
                   "id": "%s"
                 }
               }
             }
        """;
        queryJson = queryJson.formatted(id);
        SearchRequest searchRequest = new SearchRequest.Builder().withJson(new ByteArrayInputStream(queryJson.getBytes())).build();

        // Esegue la ricerca
        SearchResponse<Contenuto> response = elasticsearchClient.search(searchRequest, Contenuto.class);
        List<Hit<Contenuto>> hits = response.hits().hits();
        log.info("Trovati " + hits.size() + " contenuti:");
        Contenuto ret = null;
        if (!hits.isEmpty()) {
            ret = hits.get(0).source();
        }
        return ret;
    }

    public Contenuto loadContenutoFromELByIdAndTipo(Integer idContenuto, String tipoContenuto) throws Exception {
        String queryJson = """
             {
               "query": {
                 "bool": {
                   "must": [
                     { "term": { "idContenuto": "%d" } },
                     { "term": { "tipoContenuto": "%s" } }
                   ]
                 }
               }
             }
        """;
        queryJson = queryJson.formatted(idContenuto, tipoContenuto);

        SearchRequest searchRequest = new SearchRequest.Builder()
                .index("sepel_ai")
                .withJson(new ByteArrayInputStream(queryJson.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .build();

        // Esegue la ricerca
        SearchResponse<Contenuto> response = elasticsearchClient.search(searchRequest, Contenuto.class);
        List<Hit<Contenuto>> hits = response.hits().hits();
        //log.info("Trovati " + hits.size() + " contenuti:");
        Contenuto ret = null;
        if (!hits.isEmpty()) {
            ret = hits.get(0).source();
        }
        return ret;
    }

    public List<Contenuto> searchContenuti(ELSearch st) throws Exception {
        List<Double> searchTermEmbedding = st.getSearchTermEmbedding();
        log.info("dimensione searchTermEmbedding [{}]", searchTermEmbedding == null ? 0 : searchTermEmbedding.size());
        if (st.getRequestedMatters() == null || st.getRequestedMatters().isEmpty()) {
            throw new AppException("Selezionare almeno una materia");
        }
        ObjectMapper objectMapper = new ObjectMapper();
        String searchTermEmbeddingString = objectMapper.writeValueAsString(searchTermEmbedding);
        String domandaJson = objectMapper.writeValueAsString(st.getSearchTerm());
        String mattersJsonArray = objectMapper.writeValueAsString(st.getRequestedMatters());

        String queryJson = """
        {
            "size": 20,
            "query": {
                "script_score": {
                    "query": {
                        "bool": {
                            "filter": [
                                {"terms": {"materia": %s}},
                                {"exists": {"field": "embedding"}}
                            ]
                        }
                    },
                    "script": {
                        "source": "(cosineSimilarity(params.q, 'embedding') + 1.0) / 2.0",
                        "params": {
                            "q": %s
                        }
                    }
                }
            }
        }
        """.formatted(mattersJsonArray, searchTermEmbeddingString);
        /*
        String queryJson = """
            {
                "size": 10,
                "query": {
                    "function_score": {
                        "query": {
                            "script_score": {
                                "query": {
                                    "bool": {
                                        "filter": [
                                            {
                                                "terms": {
                                                    "materia": %s
                                                }
                                            }
                                        ],
                                        "should": [
                                            {
                                                "multi_match": {
                                                    "query": %s,
                                                    "fields": ["titolo^4", "abstract^3", "testo"],
                                                    "operator": "OR",
                                                    "minimum_should_match": "40%%",
                                                    "type": "best_fields",
                                                    "tie_breaker": 0.3
                                                }
                                            },
                                            {
                                                "multi_match": {
                                                    "query": %s,
                                                    "fields": ["titolo^5", "abstract^3", "testo^2"],
                                                    "type": "phrase",
                                                    "slop": 5
                                                }
                                            }
                                        ],
                                        "minimum_should_match": 1
                                    }
                                },
                                "script": {
                                    "source": "(cosineSimilarity(params.q, 'embedding') + 1.0) * params.alpha + _score * params.beta",
                                    "params": {
                                        "q": %s,
                                        "alpha": 0.5,
                                        "beta": 2.0
                                    }
                                }
                            }
                        },
                        "functions": [
                            {
                                "gauss": {
                                    "data": {
                                        "origin": "now",
                                        "scale": "7300d",
                                        "offset": "0d",
                                        "decay": 0.95
                                    }
                                },
                                "weight": 1.0
                            }
                        ],
                        "score_mode": "sum",
                        "boost_mode": "multiply"
                    }
                },
                "rescore": {
                    "window_size": 200,
                    "query": {
                        "rescore_query": {
                            "multi_match": {
                                "query": %s,
                                "fields": ["titolo^5", "abstract^3", "testo^2"],
                                "type": "phrase",
                                "slop": 2
                            }
                        },
                        "query_weight": 1.0,
                        "rescore_query_weight": 3.0
                    }
                }
            }
            """.formatted(mattersJsonArray, domandaJson, domandaJson, searchTermEmbeddingString, domandaJson);*/
        SearchRequest searchRequest = new SearchRequest.Builder()
                .index("sepel_ai")
                .withJson(new ByteArrayInputStream(queryJson.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .build();
        SearchResponse<Contenuto> response = elasticsearchClient.search(searchRequest, Contenuto.class);
        List<Contenuto> ret = new ArrayList<>();
        List<Hit<Contenuto>> hits = response.hits().hits();
        log.info("========== RISULTATI ELASTICSEARCH ==========");
        log.info("Query ricerca [{}]", st.getSearchTerm());
        log.info("Materie richieste [{}]", st.getRequestedMatters());
        log.info("Tempo ricerca [{} ms]", response.took());
        log.info("Trovati [{}] contenuti su EL", hits.size());
        int posizione = 0;
        for (Hit<Contenuto> hit : hits) {
            double score = hit.score() != null ? hit.score() : 0.0;
            Contenuto c = hit.source();
            if (c == null) {
                continue;
            }
            c.setScores(String.format("%.2f", score));
            c.setScore(score);
            c.setLink(Manager.linkAllegatoMap.get(c.getTipoContenuto()) + c.getIdContenuto());
            c.setTipoContenuto(Manager.typeAllegatoMap.get(c.getTipoContenuto()));
            ret.add(c);
            log.info("{} | ID: {} | Tipo: {} | Score: {} | Data: {} | Titolo: {}",
                    ++posizione, c.getIdContenuto(), c.getTipoContenuto(), score, c.getData(), c.getTitolo());
        }
        log.info("=============================================");
        return ret;
    }

}
