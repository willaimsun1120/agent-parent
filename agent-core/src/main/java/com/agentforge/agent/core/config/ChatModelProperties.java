package com.agentforge.agent.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 对话模型配置，绑定 {@code app.chat-model.*}，支持多家 OpenAI 兼容接口的模型厂商。
 *
 * <p>通过 {@code provider} 切换厂商，未显式配置 baseUrl / model 时按厂商取默认值：
 * <ul>
 *   <li>{@code dashscope}（默认）：阿里云百炼兼容模式，模型 qwen-plus</li>
 *   <li>{@code deepseek}：DeepSeek，模型 deepseek-chat</li>
 *   <li>其他任意 OpenAI 兼容服务：显式配置 baseUrl、apiKey、model 即可</li>
 * </ul>
 *
 * <p>注意：Embedding 仍走 DashScope（DeepSeek 不提供 Embedding API），见 {@link DashScopeProperties}。
 *
 * @param provider 厂商标识：dashscope / deepseek / 自定义
 * @param baseUrl  OpenAI 兼容接口地址，空则按 provider 取默认
 * @param apiKey   API 密钥
 * @param model    模型名称，空则按 provider 取默认
 */
@ConfigurationProperties(prefix = "app.chat-model")
public record ChatModelProperties(
    String provider,
    String baseUrl,
    String apiKey,
    String model,
    String fallbackProvider,
    String fallbackBaseUrl,
    String fallbackApiKey,
    String fallbackModel
) {
    /** 容灾备用模型配置（主模型调用失败时自动切换），未配置 fallbackApiKey 时为 null。 */
    public ChatModelProperties fallback() {
        if (fallbackApiKey == null || fallbackApiKey.isBlank() || "sk-xxx".equals(fallbackApiKey.trim())) {
            return null;
        }
        return new ChatModelProperties(fallbackProvider, fallbackBaseUrl, fallbackApiKey, fallbackModel,
            null, null, null, null);
    }

    public String providerOrDefault() {
        return provider == null || provider.isBlank() ? "dashscope" : provider.trim().toLowerCase();
    }

    public String baseUrlOrDefault() {
        if (baseUrl != null && !baseUrl.isBlank()) {
            return baseUrl.trim();
        }
        return switch (providerOrDefault()) {
            case "deepseek" -> "https://api.deepseek.com";
            default -> "https://dashscope.aliyuncs.com/compatible-mode/v1";
        };
    }

    public String modelOrDefault() {
        if (model != null && !model.isBlank()) {
            return model.trim();
        }
        return switch (providerOrDefault()) {
            case "deepseek" -> "deepseek-chat";
            default -> "qwen-plus";
        };
    }

    /** 是否已配置有效的 API Key（占位符 sk-xxx 视为未配置）。 */
    public boolean enabled() {
        return apiKey != null && !apiKey.isBlank() && !"sk-xxx".equals(apiKey.trim());
    }
}
