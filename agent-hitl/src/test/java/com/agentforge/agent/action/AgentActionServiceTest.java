package com.agentforge.agent.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agentforge.agent.core.exception.AgentException;
import com.agentforge.agent.core.spi.ActionExecutor;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AgentActionServiceTest {

    @BeforeAll
    static void initLambdaCache() {
        // 纯单元测试没有 MyBatis-Plus 启动过程，手动初始化 Lambda 列缓存，
        // 否则 LambdaUpdateWrapper 解析方法引用时会报 can not find lambda cache。
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), ""), AgentActionRequest.class);
    }

    private AgentActionRequestMapper mapper;
    private ActionExecutor executor;
    private AgentActionService service;

    @BeforeEach
    void setUp() {
        mapper = mock(AgentActionRequestMapper.class);
        executor = mock(ActionExecutor.class);
        when(executor.actionType()).thenReturn("submit_refund");
        service = new AgentActionService(mapper, List.of(executor), new ObjectMapper());

        AgentActionRequest pending = new AgentActionRequest();
        pending.setActionId("act-1");
        pending.setActionType("submit_refund");
        pending.setOrderNo("ORD-1001");
        pending.setPayloadJson("{}");
        pending.setStatus("PENDING");
        when(mapper.selectOne(any())).thenReturn(pending);
    }

    @Test
    void confirmExecutesOnlyAfterClaimingPending() {
        when(mapper.update(isNull(), any())).thenReturn(1);

        AgentActionRequest result = service.confirm("act-1");

        assertThat(result.getStatus()).isEqualTo("EXECUTED");
        verify(executor).execute(any());
    }

    @Test
    void confirmDoesNotExecuteWhenClaimFails() {
        // 并发场景：另一个请求已把状态改走，条件更新影响行数为 0
        when(mapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.confirm("act-1"))
            .isInstanceOf(AgentException.class);
        verify(executor, never()).execute(any());
    }

    @Test
    void rejectFailsWhenAlreadyClaimed() {
        when(mapper.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.reject("act-1", "no"))
            .isInstanceOf(AgentException.class);
    }
}
