package it.sepel.ai.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import it.sepel.ai.indexing.TokenizerAI;
import it.sepel.ai.openai.OpenAIManager;
import it.sepel.ai.mapper.ApplicationMapper;
import it.sepel.ai.search.portale.CacheRicercaPortaleAI;
import it.sepel.ai.search.portale.RicercaPortaleAI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;

@Configuration
@DependsOn("loadAppConfig")
public class ConfigurazioneAssistenteAI {

    @Bean
    public TassonomiaSepelAI tassonomiaSepelAI(
            ApplicationMapper mapper) throws Exception {
        TassonomiaSepelAI tassonomia = new TassonomiaSepelAI(mapper);
        tassonomia.caricaTassonomia();
        return tassonomia;
    }

    @Bean
    public AnalizzatoreDomandaAI analizzatoreDomandaAI(
            TassonomiaSepelAI tassonomia) {
        return new AnalizzatoreDomandaAI("gpt-5.4", tassonomia);
    }

    @Bean
    public GeneratoreEmbeddingDomandaAI generatoreEmbeddingDomandaAI(
            OpenAIManager openAIManager) {
        return testo -> openAIManager.generateEmbedding(testo)
                .stream()
                .map(Double::floatValue)
                .toList();
    }

    @Bean
    public MotoreRicercaAI motoreRicercaAI(
            ElasticsearchClient client) {
        return new MotoreRicercaAI(client);
    }

    @Bean
    public CaricatoreMetadatiAI caricatoreMetadatiAI(
            ElasticsearchClient client) {
        return new CaricatoreMetadatiAI(client);
    }

    @Bean
    public CoordinatoreRicercaAI coordinatoreRicercaAI(
            ElasticsearchClient client,
            AnalizzatoreDomandaAI analizzatore,
            GeneratoreEmbeddingDomandaAI generatoreEmbedding,
            MotoreRicercaAI motoreRicerca,
            CaricatoreMetadatiAI caricatoreMetadati) {
        return new CoordinatoreRicercaAI(
                analizzatore,
                generatoreEmbedding,
                motoreRicerca,
                new RicercaRiferimentiAI(client),
                new RicercaArticoliAI(client),
                caricatoreMetadati,
                new DeduplicatoreFontiAI());
    }

    @Bean
    public GeneratoreRispostaAI generatoreRispostaAI() {
        return new GeneratoreRispostaAI("gpt-4o");
    }

    @Bean
    public AssistenteSepelAI assistenteSepelAI(
            ElasticsearchClient client,
            TokenizerAI tokenizer,
            CoordinatoreRicercaAI coordinatore,
            GeneratoreRispostaAI generatoreRisposta) {
        return new AssistenteSepelAI(
                coordinatore,
                new SelettoreAlgoritmicoAI(),
                new CostruttoreContestoBilanciatoAI(
                        new CaricatoreDocumentiAI(client),
                        tokenizer),
                generatoreRisposta);
    }

    @Bean
    public GestoreConversazioneAI gestoreConversazioneAI(
            AnalizzatoreDomandaAI analizzatore,
            AssistenteSepelAI assistente,
            GeneratoreRispostaAI generatoreRisposta) {
        return new GestoreConversazioneAI(
                analizzatore,
                assistente,
                generatoreRisposta);
    }

    @Bean
    public CacheRicercaPortaleAI cacheRicercaPortaleAI() {
        return new CacheRicercaPortaleAI();
    }

    @Bean
    public RicercaPortaleAI ricercaPortaleAI(
            GeneratoreEmbeddingDomandaAI generatoreEmbedding,
            MotoreRicercaAI motoreRicerca,
            CaricatoreMetadatiAI caricatoreMetadati,
            CacheRicercaPortaleAI cache) {
        return new RicercaPortaleAI(
                generatoreEmbedding,
                motoreRicerca,
                caricatoreMetadati,
                cache);
    }
}
