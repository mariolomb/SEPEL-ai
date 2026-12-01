package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.indexing.domain.DocumentoAI;
import it.sepel.ai.indexing.domain.MetadatiGiuridiciAI;
import it.sepel.ai.mapper.ApplicationMapper;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.apache.http.HttpHost;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.pooled.PooledDataSource;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.elasticsearch.client.RestClient;

public class TestCorrispondenzaMetadatiAI {

    public static void main(String[] args) throws Exception {
        List<MetadatiGiuridiciAI> metadati = caricaMetadati();
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            verificaCorrispondenza(client, metadati);
        }
    }

    private static List<MetadatiGiuridiciAI> caricaMetadati() throws Exception {
        PooledDataSource dataSource = new PooledDataSource(
                "com.mysql.cj.jdbc.Driver",
                "jdbc:mysql://localhost:3306/SEPEL-ai",
                "sepel",
                "sepel");
        try {
            Environment environment = new Environment(
                    "test", new JdbcTransactionFactory(), dataSource);
            Configuration configuration = new Configuration(environment);
            try (InputStream input = Resources.getResourceAsStream("maps/ApplicationMapper.xml")) {
                XMLMapperBuilder parser = new XMLMapperBuilder(
                        input, configuration,
                        "maps/ApplicationMapper.xml",
                        configuration.getSqlFragments());
                parser.parse();
            }
            SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);
            try (SqlSession session = factory.openSession()) {
                return session.getMapper(ApplicationMapper.class).loadMetadatiGiuridiciAI();
            }
        } finally {
            dataSource.forceCloseAll();
        }
    }

    private static void verificaCorrispondenza(
            ElasticsearchClient client,
            List<MetadatiGiuridiciAI> metadati) throws Exception {
        Set<String> idsMysql = new HashSet<>();
        for (MetadatiGiuridiciAI m : metadati) {
            if (!idsMysql.add(m.idDocumento())) {
                throw new IllegalStateException("ID MySQL duplicato: " + m.idDocumento());
            }
        }
        Set<String> idsElastic = new HashSet<>();
        for (String tipo : List.of("NORMATIVA", "GIURISPRUDENZA", "PRASSI")) {
            SearchResponse<DocumentoAI> response = client.search(s -> s
                    .index(IndexManagerAI.INDICE_DOCUMENTI)
                    .size(10000)
                    .trackTotalHits(t -> t.enabled(true))
                    .query(q -> q.term(t -> t
                            .field("tipoContenuto")
                            .value(tipo)))
                    .source(src -> src.filter(f -> f.includes("idDocumento"))),
                    DocumentoAI.class);
            if (response.timedOut() || response.shards().failed().intValue() > 0) {
                throw new IllegalStateException("Ricerca Elasticsearch incompleta: " + tipo);
            }
            if (response.hits().total() == null
                    || response.hits().total().value() != response.hits().hits().size()) {
                throw new IllegalStateException("Non sono stati recuperati tutti i documenti: " + tipo);
            }
            for (Hit<DocumentoAI> hit : response.hits().hits()) {
                if (hit.source() == null || hit.source().getIdDocumento() == null) {
                    throw new IllegalStateException("Documento Elasticsearch senza identificativo");
                }
                String id = hit.source().getIdDocumento();
                if (!id.equals(hit.id())) {
                    throw new IllegalStateException("Identificativo Elasticsearch incoerente: " + id);
                }
                if (!idsElastic.add(id)) {
                    throw new IllegalStateException("ID Elasticsearch duplicato: " + id);
                }
            }
            System.out.println("ELASTICSEARCH " + tipo + ": " + response.hits().hits().size());
        }
        Set<String> comuni = new HashSet<>(idsMysql);
        comuni.retainAll(idsElastic);
        Set<String> soloMysql = new TreeSet<>(idsMysql);
        soloMysql.removeAll(idsElastic);
        Set<String> soloElastic = new TreeSet<>(idsElastic);
        soloElastic.removeAll(idsMysql);
        System.out.println("\n========== CORRISPONDENZA ==========");
        System.out.println("METADATI MYSQL: " + idsMysql.size());
        System.out.println("DOCUMENTI ELASTICSEARCH: " + idsElastic.size());
        System.out.println("IDENTIFICATIVI COMUNI: " + comuni.size());
        System.out.println("SOLO MYSQL: " + soloMysql.size());
        System.out.println("SOLO ELASTICSEARCH: " + soloElastic.size());
        System.out.println("\n========== SOLO MYSQL ==========");
        soloMysql.forEach(System.out::println);
        System.out.println("\n========== SOLO ELASTICSEARCH ==========");
        soloElastic.forEach(System.out::println);
    }
}
