package com.agentforge.agent.action;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 待确认写操作过期清理任务。
 *
 * <p>每小时扫描一次，将超过有效期（默认 72 小时，可通过
 * {@code app.hitl.pending-ttl-hours} 配置）仍为 PENDING 的操作标记为 EXPIRED。
 */
@Component
public class PendingActionExpiryJob {

    private final AgentActionService actionService;
    private final Duration ttl;

    public PendingActionExpiryJob(AgentActionService actionService,
                                  @Value("${app.hitl.pending-ttl-hours:72}") long ttlHours) {
        this.actionService = actionService;
        this.ttl = Duration.ofHours(ttlHours);
    }

    @Scheduled(fixedDelayString = "${app.hitl.expiry-check-ms:3600000}")
    public void expireStalePending() {
        actionService.expireStalePending(ttl);
    }
}
