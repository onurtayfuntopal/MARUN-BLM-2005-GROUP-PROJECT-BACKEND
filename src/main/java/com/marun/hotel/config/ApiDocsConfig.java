package com.marun.hotel.config;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.math.BigDecimal;
import java.util.ArrayList;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * JSON biçimi ve OpenAPI sözleşmesi. Tutarlar ondalık metin olarak gider ({@code "3933.00"}): JavaScript'in
 * sayı tipi kuruşları kaybedebilir. OpenAPI'de de metin görünür; Next.js tipleri buna göre üretilir.
 */
@Configuration(proxyBeanMethods = false)
public class ApiDocsConfig {

    public static final String BEARER = "bearer";

    static {
        SpringDocUtils.getConfig().replaceWithSchema(BigDecimal.class,
                new StringSchema().format("decimal").pattern("^-?\\d+(\\.\\d+)?$").example("3933.00"));
    }

    @Bean
    JsonMapperBuilderCustomizer decimalsAsText() {
        return builder -> builder.withConfigOverride(BigDecimal.class,
                o -> o.setFormat(JsonFormat.Value.forShape(JsonFormat.Shape.STRING)));
    }

    /**
     * Yanıt şemalarında her alan her zaman gönderilir (değeri {@code null} olabilir). İstek şemalarının zorunlu
     * alanları ise doğrulama anotasyonlarından gelir. Böylece üretilen TypeScript tiplerinde yanıt alanları
     * isteğe bağlı görünmez.
     */
    @Bean
    OpenApiCustomizer responseFieldsArePresent() {
        return api -> {
            if (api.getComponents() == null || api.getComponents().getSchemas() == null) {
                return;
            }
            api.getComponents().getSchemas().forEach((name, schema) -> {
                if (!name.endsWith("Request") && schema.getProperties() != null) {
                    schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
                }
            });
        };
    }

    @Bean
    OpenAPI hotelApi() {
        return new OpenAPI()
                .info(new Info().title("MARUN Otel Rezervasyon API").version("v1")
                        .description("""
                                Next.js arayüzünün kullandığı REST API. Tarihler YYYY-MM-DD, anlar UTC ISO-8601, \
                                tutarlar ondalık metindir. Hatalar application/problem+json biçiminde ve sabit bir \
                                `code` alanıyla döner."""))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
