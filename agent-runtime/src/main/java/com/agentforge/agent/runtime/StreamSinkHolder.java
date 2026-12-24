package com.agentforge.agent.runtime;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * 真流式输出通道：SSE 请求线程在执行编排前绑定 delta 回调，
 * manual 模式生成回答时若检测到通道存在，则走模型真流式逐 token 推送，
 * 而不是等完整答案后切片模拟。
 */
public final class StreamSinkHolder {

    private static final ThreadLocal<Consumer<String>> SINK = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> STREAMED = new ThreadLocal<>();

    private StreamSinkHolder() {
    }

    public static void set(Consumer<String> sink) {
        SINK.set(sink);
        STREAMED.set(false);
    }

    public static Optional<Consumer<String>> peek() {
        return Optional.ofNullable(SINK.get());
    }

    public static void markStreamed() {
        STREAMED.set(true);
    }

    public static boolean wasStreamed() {
        return Boolean.TRUE.equals(STREAMED.get());
    }

    public static void clear() {
        SINK.remove();
        STREAMED.remove();
    }
}
