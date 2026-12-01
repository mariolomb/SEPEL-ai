package it.sepel.ai.search;

import it.sepel.ai.mapper.ApplicationMapper;
import it.sepel.ai.indexing.TokenizerAI;
import org.apache.ibatis.datasource.pooled.PooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import java.io.InputStream;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;

public class TestTassonomiaSepelAI {

    public static void main(String[] args) throws Exception {
        PooledDataSource dataSource = new PooledDataSource(
                "com.mysql.cj.jdbc.Driver",
                "jdbc:mysql://localhost:3306/SEPEL-ai",
                "sepel",
                "sepel");
        try {
            Environment environment = new Environment(
                    "test",
                    new JdbcTransactionFactory(),
                    dataSource);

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
                TokenizerAI tokenizer = new TokenizerAI();
                System.out.println(tassonomia.getPromptTassonomia());
                System.out.println("MATERIE: " + tassonomia.getNumeroMaterie());
                System.out.println("ARGOMENTI: " + tassonomia.getNumeroArgomenti());
                System.out.println("OGGETTI: " + tassonomia.getNumeroOggetti());
                System.out.println("TOKEN PROMPT: " + tokenizer.contaToken(tassonomia.getPromptTassonomia()));
                verifica(tassonomia, new ClassificazioneDomandaAI(10, 230, 1620), true);
                verifica(tassonomia, new ClassificazioneDomandaAI(10, 230, null), true);
                verifica(tassonomia, new ClassificazioneDomandaAI(10, null, null), true);
                verifica(tassonomia, new ClassificazioneDomandaAI(20, 290, null), true);
                verifica(tassonomia, new ClassificazioneDomandaAI(40, 550, 2000), true);
                verifica(tassonomia, new ClassificazioneDomandaAI(40, 551, 2000), false);
                verifica(tassonomia, new ClassificazioneDomandaAI(30, 230, 1620), false);
                verifica(tassonomia, new ClassificazioneDomandaAI(10, 180, 1620), false);
                verifica(tassonomia, new ClassificazioneDomandaAI(999, null, null), false);
                System.out.println("TUTTI I TEST SUPERATI");
            }
        } finally {
            dataSource.forceCloseAll();
        }
    }

    private static void verifica(TassonomiaSepelAI tassonomia, ClassificazioneDomandaAI c, boolean atteso) {
        boolean risultato = tassonomia.isValida(c);
        System.out.println(c + " | valido: " + risultato);
        if (risultato != atteso) {
            throw new IllegalStateException("Test fallito: " + c);
        }
    }
}
