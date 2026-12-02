package it.sepel.ai.config;

import it.sepel.ai.filter.IpWhiteListFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FilterConfiguration {

    @Bean
    public FilterRegistrationBean<IpWhiteListFilter> loggingFilter() {
        FilterRegistrationBean<IpWhiteListFilter> registrationBean = new FilterRegistrationBean<>();
        registrationBean.setFilter(new IpWhiteListFilter());
        registrationBean.addUrlPatterns(
                "/getEmbeddingString",
                "/api/ricerca-portale");
        registrationBean.setOrder(1);
        return registrationBean;
    }
}
