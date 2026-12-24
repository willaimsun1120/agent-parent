package com.agentforge.agent.config;

import java.time.Duration;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/**
 * 全局 HTTP 客户端超时配置。
 *
 * <p>所有通过 {@code RestClient.Builder} 构建的客户端（模型 API、Embedding、向量库）
 * 统一设置连接与读取超时，避免外部服务卡住时请求线程无限挂起、拖死线程池。
 */
@Configuration
public class HttpClientTimeoutConfiguration {

    /** 连接超时。 */
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /** 读取超时：模型生成较慢，给足 60 秒但不无限等待。 */
    static final Duration READ_TIMEOUT = Duration.ofSeconds(60);

    @Bean
    public RestClientCustomizer restClientTimeoutCustomizer() {
        return builder -> {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(CONNECT_TIMEOUT);
            factory.setReadTimeout(READ_TIMEOUT);
            builder.requestFactory(factory);
        };
    }
}
