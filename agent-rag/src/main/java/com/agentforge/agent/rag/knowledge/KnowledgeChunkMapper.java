package com.agentforge.agent.rag.knowledge;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 知识库切片表 MyBatis-Plus Mapper。
 *
 * <p>提供 {@link KnowledgeChunk} 的 CRUD 能力，供 {@link KnowledgeChunkService} 重建切片时使用。
 */
public interface KnowledgeChunkMapper extends BaseMapper<KnowledgeChunk> {
}
