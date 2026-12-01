package it.sepel.ai.indexing;

import it.sepel.ai.indexing.domain.MetadatiGiuridiciAI;
import it.sepel.ai.mapper.ApplicationMapper;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.datasource.pooled.PooledDataSource;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;

public class TestMetadatiGiuridiciAI {

    public static void main(String[] args) throws Exception {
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
                ApplicationMapper mapper = session.getMapper(ApplicationMapper.class);
                long start = System.currentTimeMillis();
                List<MetadatiGiuridiciAI> metadati = mapper.loadMetadatiGiuridiciAI();
                long tempo = System.currentTimeMillis() - start;
                System.out.println("METADATI CARICATI: " + metadati.size());
                System.out.println("TEMPO CARICAMENTO: " + tempo + " ms");
                verificaMetadati(metadati);
                stampaCampione(metadati);
            }
        } finally {
            dataSource.forceCloseAll();
        }
    }

    private static void verificaMetadati(List<MetadatiGiuridiciAI> metadati) {
        Map<String, Integer> conteggi = new TreeMap<>();
        Set<String> identificativi = new HashSet<>();
        int duplicati = 0;
        int senzaNumero = 0;
        int senzaData = 0;
        int senzaNatura = 0;
        int senzaOrgano = 0;
        int senzaTitolo = 0;
        int idNonValidi = 0;
        for (MetadatiGiuridiciAI m : metadati) {
            conteggi.merge(m.tipoContenuto(), 1, Integer::sum);
            if (!identificativi.add(m.idDocumento())) {
                duplicati++;
                System.out.println("DUPLICATO: " + m.idDocumento());
            }
            if (m.idContenuto() == null || !(m.tipoContenuto() + ":" + m.idContenuto()).equals(m.idDocumento())) {
                idNonValidi++;
            }
            if (m.numeroAtto() == null || m.numeroAtto().isBlank()) {
                senzaNumero++;
            }
            if (m.dataAtto() == null || m.dataAtto().isBlank()) {
                senzaData++;
            }
            if (m.idNaturaAtto() == null) {
                senzaNatura++;
            }
            if ("GIURISPRUDENZA".equals(m.tipoContenuto()) && m.idOrgano() == null) {
                senzaOrgano++;
            }
            if (m.titolo() == null || m.titolo().isBlank()) {
                senzaTitolo++;
            }
        }
        System.out.println("\n========== DISTRIBUZIONE ==========");
        conteggi.forEach((tipo, numero)
                -> System.out.println(tipo + ": " + numero));
        System.out.println("\n========== QUALITA METADATI ==========");
        System.out.println("IDENTIFICATIVI DISTINTI: " + identificativi.size());
        System.out.println("IDENTIFICATIVI DUPLICATI: " + duplicati);
        System.out.println("IDENTIFICATIVI NON VALIDI: " + idNonValidi);
        System.out.println("SENZA NUMERO: " + senzaNumero);
        System.out.println("SENZA DATA: " + senzaData);
        System.out.println("SENZA NATURA: " + senzaNatura);
        System.out.println("GIURISPRUDENZA SENZA ORGANO: " + senzaOrgano);
        System.out.println("SENZA TITOLO: " + senzaTitolo);
    }

    private static void stampaCampione(List<MetadatiGiuridiciAI> metadati) {
        List<String> documentiTest = List.of(
                "NORMATIVA:101965",
                "NORMATIVA:102274",
                "NORMATIVA:127709",
                "NORMATIVA:127812",
                "GIURISPRUDENZA:125599",
                "GIURISPRUDENZA:117700",
                "GIURISPRUDENZA:124205",
                "GIURISPRUDENZA:124213",
                "GIURISPRUDENZA:124311",
                "PRASSI:125604",
                "PRASSI:127818",
                "PRASSI:127868",
                "PRASSI:98279");
        System.out.println("\n========== CAMPIONE METADATI ==========");
        for (String id : documentiTest) {
            MetadatiGiuridiciAI m = metadati.stream()
                    .filter(v -> id.equals(v.idDocumento()))
                    .findFirst()
                    .orElse(null);
            if (m == null) {
                System.out.println("\nDOCUMENTO ASSENTE: " + id);
                continue;
            }
            System.out.println("\nDOCUMENTO: " + m.idDocumento());
            System.out.println("TITOLO: " + m.titolo());
            System.out.println("NATURA: " + m.naturaAtto() + " [" + m.idNaturaAtto() + "]");
            System.out.println("NUMERO: " + m.numeroAtto());
            System.out.println("DATA: " + m.dataAtto());
            System.out.println("ANNO: " + m.annoAtto());
            System.out.println("ORGANO: " + m.organo() + " [" + m.idOrgano() + "]");
            System.out.println("REGIONE: " + m.idRegione());
            System.out.println("PROTOCOLLO: " + m.protocollo());
            System.out.println("NUMERO GU: " + m.numeroGU());
            System.out.println("DATA GU: " + m.dataGU());
        }
    }
}
