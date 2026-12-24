package com.agentforge.agent.runtime;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 意图识别：优先用模型做结构化分类（只返回意图标签），
 * 模型未配置或调用失败时降级为关键词匹配。
 *
 * <p>相比纯关键词，模型分类能区分「好的」是确认退款还是随口应答，
 * 减少误触发写操作；关键词仅作离线兜底。
 */
@Component
public class IntentClassifier {
    private static final Logger log = LoggerFactory.getLogger(IntentClassifier.class);

    public enum Intent {
        /** 确认提交退款 */
        CONFIRM_REFUND,
        /** 要求补发/重试权益 */
        RETRY_BENEFIT,
        /** 其他 */
        OTHER
    }

    private static final String SYSTEM_PROMPT = """
        你是一个意图分类器。结合对话历史判断用户当前这句话的意图，只返回以下标签之一，不要返回其他内容：
        CONFIRM_REFUND：用户明确确认要提交/登记退款申请
        RETRY_BENEFIT：用户要求补发或重新发放权益
        OTHER：其他情况，包括随口应答、询问状态、闲聊
        """;

    private static final List<String> REFUND_KEYWORDS = List.of(
        "需要退款", "要退款", "申请退款", "提交退款", "发起退款", "登记退款", "帮我退", "我要退", "帮我提交", "帮我登记");
    private static final List<String> BENEFIT_KEYWORDS = List.of(
        "补发", "重试", "重新发放", "重发权益", "补发权益");

    private final OpenAiCompatibleChatClient chatClient;

    public IntentClassifier(OpenAiCompatibleChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public Intent classify(String question, String history) {
        if (question == null || question.isBlank()) {
            return Intent.OTHER;
        }
        if (chatClient.enabled()) {
            try {
                String raw = chatClient.chat(SYSTEM_PROMPT,
                    "对话历史：\n" + (history == null ? "" : history) + "\n\n用户当前说：" + question);
                Intent intent = parse(raw);
                log.info("意图分类（模型）intent={} raw={}", intent, raw.trim());
                return intent;
            } catch (RuntimeException ex) {
                log.warn("意图分类模型调用失败，降级关键词 error={}", ex.getMessage());
            }
        }
        return classifyByKeyword(question);
    }

    private Intent parse(String raw) {
        if (raw == null) {
            return Intent.OTHER;
        }
        String text = raw.trim().toUpperCase();
        if (text.contains("CONFIRM_REFUND")) {
            return Intent.CONFIRM_REFUND;
        }
        if (text.contains("RETRY_BENEFIT")) {
            return Intent.RETRY_BENEFIT;
        }
        return Intent.OTHER;
    }

    private Intent classifyByKeyword(String question) {
        if (BENEFIT_KEYWORDS.stream().anyMatch(question::contains)) {
            return Intent.RETRY_BENEFIT;
        }
        if (REFUND_KEYWORDS.stream().anyMatch(question::contains)) {
            return Intent.CONFIRM_REFUND;
        }
        return Intent.OTHER;
    }
}
