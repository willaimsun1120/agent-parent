package com.agentforge.agent.runtime;

import com.agentforge.agent.core.config.ChatModelProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * OpenAI 兼容协议对话模型客户端，支持多厂商与容灾切换。
 *
 * <p>DashScope 兼容模式、DeepSeek 及其他 OpenAI 兼容服务共用同一套
 * {@code POST /chat/completions} 调用，切换厂商只需改 {@code app.chat-model.*} 配置；
 * 主模型调用失败且配置了 fallback 时自动切换到备用模型。
 */
@Component
public class OpenAiCompatibleChatClient {
    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleChatClient.class);

    private final ChatModelProperties properties;
    private final RestClient.Builder builder;
    private final TokenUsageTracker tokenUsageTracker;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleChatClient(ChatModelProperties properties, RestClient.Builder builder,
                                      TokenUsageTracker tokenUsageTracker, ObjectMapper objectMapper) {
        this.properties = properties;
        this.builder = builder;
        this.tokenUsageTracker = tokenUsageTracker;
        this.objectMapper = objectMapper;
    }

    public boolean enabled() {
        return properties.enabled();
    }

    public String provider() {
        return properties.providerOrDefault();
    }

    public String model() {
        return properties.modelOrDefault();
    }

    /**
     * 发送一轮对话（system + user），返回模型回复文本；主模型失败时自动容灾切换。
     *
     * @throws RuntimeException 主备模型都失败时抛出，由调用方决定降级策略
     */
    public String chat(String systemPrompt, String userPrompt) {
        try {
            return chatOnce(properties, systemPrompt, userPrompt);
        } catch (RuntimeException ex) {
            ChatModelProperties fallback = properties.fallback();
            if (fallback == null) {
                throw ex;
            }
            log.warn("主模型调用失败，容灾切换 provider={} model={} error={}",
                fallback.providerOrDefault(), fallback.modelOrDefault(), ex.getMessage());
            return chatOnce(fallback, systemPrompt, userPrompt);
        }
    }

    /**
     * 真流式对话：逐 token 回调 {@code onDelta}，返回完整回复文本。
     * 主模型流式失败且尚未输出任何内容时，容灾切换到备用模型重试。
     */
    public String streamChat(String systemPrompt, String userPrompt, Consumer<String> onDelta) {
        StringBuilder full = new StringBuilder();
        try {
            streamOnce(properties, systemPrompt, userPrompt, delta -> {
                full.append(delta);
                onDelta.accept(delta);
            });
            return full.toString();
        } catch (RuntimeException ex) {
            ChatModelProperties fallback = properties.fallback();
            if (fallback == null || full.length() > 0) {
                throw ex;
            }
            log.warn("主模型流式调用失败，容灾切换 provider={} model={} error={}",
                fallback.providerOrDefault(), fallback.modelOrDefault(), ex.getMessage());
            StringBuilder fallbackFull = new StringBuilder();
            streamOnce(fallback, systemPrompt, userPrompt, delta -> {
                fallbackFull.append(delta);
                onDelta.accept(delta);
            });
            return fallbackFull.toString();
        }
    }

    @SuppressWarnings("unchecked")
    private String chatOnce(ChatModelProperties props, String systemPrompt, String userPrompt) {
        log.info("调用对话模型 provider={} model={}", props.providerOrDefault(), props.modelOrDefault());
        Map<String, Object> response = builder.baseUrl(props.baseUrlOrDefault()).build().post()
            .uri("/chat/completions")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())
            .contentType(MediaType.APPLICATION_JSON)
            .body(requestBody(props, systemPrompt, userPrompt, false))
            .retrieve()
            .body(Map.class);
        recordUsage(props, response.get("usage"));
        List<Object> choices = (List<Object>) response.get("choices");
        Map<String, Object> message = (Map<String, Object>) ((Map<String, Object>) choices.get(0)).get("message");
        return String.valueOf(message.get("content"));
    }

    private void streamOnce(ChatModelProperties props, String systemPrompt, String userPrompt,
                            Consumer<String> onDelta) {
        log.info("流式调用对话模型 provider={} model={}", props.providerOrDefault(), props.modelOrDefault());
        try {
            String body = objectMapper.writeValueAsString(requestBody(props, systemPrompt, userPrompt, true));
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.baseUrlOrDefault() + "/chat/completions"))
                .timeout(Duration.ofSeconds(120))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
            HttpResponse<java.io.InputStream> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("模型流式接口返回 " + response.statusCode());
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if ("[DONE]".equals(data)) {
                        break;
                    }
                    JsonNode delta = objectMapper.readTree(data)
                        .path("choices").path(0).path("delta").path("content");
                    if (delta.isTextual() && !delta.asText().isEmpty()) {
                        onDelta.accept(delta.asText());
                    }
                }
            }
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("模型流式调用失败: " + ex.getMessage(), ex);
        }
    }

    private Map<String, Object> requestBody(ChatModelProperties props, String systemPrompt,
                                            String userPrompt, boolean stream) {
        return Map.of(
            "model", props.modelOrDefault(),
            "stream", stream,
            "messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)
            )
        );
    }

    @SuppressWarnings("unchecked")
    private void recordUsage(ChatModelProperties props, Object usage) {
        if (usage instanceof Map<?, ?> map) {
            long prompt = map.get("prompt_tokens") instanceof Number n ? n.longValue() : 0;
            long completion = map.get("completion_tokens") instanceof Number n ? n.longValue() : 0;
            tokenUsageTracker.record(props.providerOrDefault(), props.modelOrDefault(), prompt, completion);
        }
    }
}
