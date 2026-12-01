package it.sepel.ai.search;

import it.sepel.ai.mapper.ApplicationMapper;
import java.io.InputStream;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.pooled.PooledDataSource;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;

public final class TestFactoryAI {

    private TestFactoryAI() {
    }

    public static TassonomiaSepelAI caricaTassonomia() throws Exception {
        PooledDataSource dataSource = new PooledDataSource(
                "com.mysql.cj.jdbc.Driver",
                "jdbc:mysql://localhost:3306/SEPEL-ai",
                "sepel",
                "sepel");
        try {
            Environment environment = new Environment(
                    "test", new JdbcTransactionFactory(), dataSource);
            Configuration configuration = new Configuration(environment);
            String resource = "maps/ApplicationMapper.xml";
            try (InputStream inputStream = Resources.getResourceAsStream(resource)) {
                XMLMapperBuilder xmlMapperBuilder = new XMLMapperBuilder(
                        inputStream, configuration, resource, configuration.getSqlFragments());
                xmlMapperBuilder.parse();
            }
            SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);
            try (SqlSession session = factory.openSession()) {
                ApplicationMapper mapper = session.getMapper(ApplicationMapper.class);
                TassonomiaSepelAI tassonomia = new TassonomiaSepelAI(mapper);
                tassonomia.caricaTassonomia();
                return tassonomia;
            }
        } finally {
            dataSource.forceCloseAll();
        }
    }
}
