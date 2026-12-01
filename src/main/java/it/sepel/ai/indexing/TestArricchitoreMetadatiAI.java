package it.sepel.ai.indexing;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import it.sepel.ai.indexing.domain.MetadatiGiuridiciAI;
import it.sepel.ai.mapper.ApplicationMapper;
import java.io.InputStream;
import java.util.List;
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

public class TestArricchitoreMetadatiAI {

    private static final boolean SIMULAZIONE = true;

    public static void main(String[] args) throws Exception {
        List<MetadatiGiuridiciAI> metadati = caricaMetadati();
        try (RestClientTransport transport = new RestClientTransport(
                RestClient.builder(new HttpHost("localhost", 9200, "http")).build(),
                new JacksonJsonpMapper())) {
            ElasticsearchClient client = new ElasticsearchClient(transport);
            ArricchitoreMetadatiAI arricchitore = new ArricchitoreMetadatiAI(client);
            if (SIMULAZIONE) {
                arricchitore.simula(metadati);
            } else {
                arricchitore.arricchisci(metadati);
            }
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
}
