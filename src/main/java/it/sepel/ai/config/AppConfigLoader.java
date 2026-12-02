package it.sepel.ai.config;

import it.sepel.ai.mapper.ApplicationMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfigLoader {

    private static final Logger log = LoggerFactory.getLogger(AppConfigLoader.class);

    @Bean("loadAppConfig")
    public Boolean loadAppConfig(ApplicationMapper mapper) {
        String apiKey = mapper.loadConfigProperty("OPENAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("OPENAI_API_KEY non trovata nel database");
        }
        System.setProperty("OPENAI_API_KEY", apiKey.trim());
        log.info("OPENAI_API_KEY caricata correttamente dal database");
        return Boolean.TRUE;
    }
}
