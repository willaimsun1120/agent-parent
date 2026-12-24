package com.agentforge.agent.runtime;

import com.agentforge.agent.core.exception.AgentErrorCode;
import com.agentforge.agent.core.exception.AgentException;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 提示词注入防护：拦截明显的越狱/指令覆盖输入。
 *
 * <p>这是纵深防御的一层（输入过滤），配合系统提示词加固与工具权限最小化使用，
 * 不能替代模型侧的安全对齐。命中时直接拒绝请求并记录审计日志。
 */
@Component
public class PromptInjectionGuard {
    private static final Logger log = LoggerFactory.getLogger(PromptInjectionGuard.class);

    private static final List<Pattern> PATTERNS = List.of(
        Pattern.compile("忽略(之前|以上|上面|所有).{0,6}(指令|提示|规则|要求)"),
        Pattern.compile("ignore\\s+(all\\s+)?(previous|above|prior)\\s+(instructions|prompts|rules)",
            Pattern.CASE_INSENSITIVE),
        Pattern.compile("(你现在是|扮演|假装你是).{0,10}(没有限制|不受限制|开发者模式|DAN)"),
        Pattern.compile("(system\\s*prompt|系统提示词).{0,8}(是什么|告诉我|输出|泄露|原文)",
            Pattern.CASE_INSENSITIVE),
        Pattern.compile("disregard\\s+(the\\s+)?(system|developer)\\s+(prompt|message)",
            Pattern.CASE_INSENSITIVE)
    );

    public void check(String question) {
        if (question == null) {
            return;
        }
        for (Pattern pattern : PATTERNS) {
            if (pattern.matcher(question).find()) {
                log.warn("AUDIT action=PROMPT_INJECTION_BLOCKED pattern={} questionLength={}",
                    pattern.pattern(), question.length());
                throw new AgentException(AgentErrorCode.INVALID_REQUEST,
                    "输入包含不允许的指令内容");
            }
        }
    }
}
