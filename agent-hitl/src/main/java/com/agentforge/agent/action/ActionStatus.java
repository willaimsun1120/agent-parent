package com.agentforge.agent.action;

/**
 * HITL 写操作状态机。
 *
 * <p>状态流转：PENDING → EXECUTING → EXECUTED / FAILED；PENDING → REJECTED。
 * EXECUTING 是 confirm 原子抢占的中间态，防止并发重复执行。
 */
public enum ActionStatus {

    /** 待人工确认 */
    PENDING,

    /** 已被某个 confirm 请求抢占，正在执行 */
    EXECUTING,

    /** 已确认并执行成功 */
    EXECUTED,

    /** 已被人工拒绝 */
    REJECTED,

    /** 执行失败，结果不确定，需排查后新建 action 重试 */
    FAILED,

    /** 待确认超时未处理，已自动过期 */
    EXPIRED
}
