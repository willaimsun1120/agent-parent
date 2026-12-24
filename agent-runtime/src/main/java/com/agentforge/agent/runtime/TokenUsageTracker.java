package com.agentforge.agent.runtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Token 用量与成本观测：按 provider/model 累计 prompt/completion token，
 * 并按内置单价估算费用（元/千 token，可按实际合同价调整）。
 */
@Component
public class TokenUsageTracker {
    private static final Logger log = LoggerFactory.getLogger(TokenUsageTracker.class);

    /** 各模型估算单价（元/千 token）：[输入, 输出]。 */
    private static final Map<String, double[]> PRICES = Map.of(
        "qwen-plus", new double[]{0.0008, 0.002},
        "deepseek-chat", new double[]{0.001, 0.002}
    );
    private static final double[] DEFAULT_PRICE = {0.001, 0.002};

    private final ConcurrentHashMap<String, Usage> usages = new ConcurrentHashMap<>();

    private static final class Usage {
        final LongAdder calls = new LongAdder();
        final LongAdder promptTokens = new LongAdder();
        final LongAdder completionTokens = new LongAdder();
    }

    public void record(String provider, String model, long promptTokens, long completionTokens) {
        Usage usage = usages.computeIfAbsent(provider + "/" + model, k -> new Usage());
        usage.calls.increment();
        usage.promptTokens.add(promptTokens);
        usage.completionTokens.add(completionTokens);
        log.info("TOKEN_USAGE provider={} model={} promptTokens={} completionTokens={} userId={}",
            provider, model, promptTokens, completionTokens,
            UserContextHolder.currentUserId().orElse("-"));
    }

    /** 用量快照：key 为 provider/model，含调用次数、token 数与估算费用（元）。 */
    public Map<String, Map<String, Object>> snapshot() {
        Map<String, Map<String, Object>> result = new ConcurrentHashMap<>();
        usages.forEach((key, usage) -> {
            String model = key.substring(key.indexOf('/') + 1);
            double[] price = PRICES.getOrDefault(model, DEFAULT_PRICE);
            double cost = usage.promptTokens.sum() / 1000.0 * price[0]
                + usage.completionTokens.sum() / 1000.0 * price[1];
            result.put(key, Map.of(
                "calls", usage.calls.sum(),
                "promptTokens", usage.promptTokens.sum(),
                "completionTokens", usage.completionTokens.sum(),
                "estimatedCostYuan", Math.round(cost * 10000) / 10000.0
            ));
        });
        return result;
    }
}
