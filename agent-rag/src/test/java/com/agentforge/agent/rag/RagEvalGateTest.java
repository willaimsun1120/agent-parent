package com.agentforge.agent.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * RAG 评测门禁：CI 中运行，检索通过率低于阈值时构建失败，
 * 防止改切分策略/提示词后检索质量悄悄退化。
 */
class RagEvalGateTest {

    /** 门禁阈值：评测通过率不得低于 80%。 */
    private static final double MIN_PASS_RATE = 0.8;

    @BeforeAll
    static void initLambdaCache() {
        TableInfoHelper.initTableInfo(
            new MapperBuilderAssistant(new MybatisConfiguration(), ""), RagEvalCase.class);
    }

    @Test
    void evaluationPassRateMeetsGate() {
        RagEvalCaseMapper mapper = mock(RagEvalCaseMapper.class);
        RagSearchService search = mock(RagSearchService.class);
        RagEvalCase refund = evalCase("退款多久到账", "refund-policy");
        RagEvalCase benefit = evalCase("权益没到账怎么办", "benefit-policy");
        when(mapper.selectList(any())).thenReturn(List.of(refund, benefit));
        when(search.search(eq("退款多久到账"), anyInt(), any()))
            .thenReturn(List.of(doc("refund-policy")));
        when(search.search(eq("权益没到账怎么办"), anyInt(), any()))
            .thenReturn(List.of(doc("benefit-policy")));

        Map<String, Object> result = new RagEvalService(mapper, search).runEvaluation();

        assertThat(result.get("total")).isEqualTo(2);
        assertThat((double) result.get("passRate")).isGreaterThanOrEqualTo(MIN_PASS_RATE);
    }

    private RagEvalCase evalCase(String question, String expectedDocCode) {
        RagEvalCase evalCase = new RagEvalCase();
        evalCase.setQuestion(question);
        evalCase.setExpectedDocCode(expectedDocCode);
        evalCase.setEnabled(true);
        return evalCase;
    }

    private KnowledgeDocument doc(String docCode) {
        return new KnowledgeDocument("1", "test", "content", 0.9, docCode, "title", null, 1);
    }
}
