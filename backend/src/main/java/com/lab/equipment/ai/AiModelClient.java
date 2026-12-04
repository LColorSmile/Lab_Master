package com.lab.equipment.ai;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.*;

/** 集中管理模型调用、超时和容量限制。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AiModelClient {
    private final ChatModel chatModel;
    @Value("${lab.ai.timeout-seconds:30}")
    private long timeoutSeconds = 30;

    // 满载时直接降级，不能在请求线程执行阻塞调用而绕过超时控制。
    private final ExecutorService executor = new ThreadPoolExecutor(
            4, 16, 60L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(64),
            task -> {
                Thread thread = new Thread(task, "ai-call-" + task.hashCode());
                thread.setDaemon(true);
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());

    public String chat(List<Message> messages) {
        return chat(messages, timeoutSeconds);
    }

    public String chat(List<Message> messages, long timeout) {
        String reply = execute(() -> chatModel.call(new Prompt(messages)).getResult().getOutput().getContent(), timeout);
        return reply == null || reply.isBlank() ? null : reply;
    }

    public <T> T execute(Callable<T> call, long timeout) {
        Future<T> future = null;
        try {
            future = executor.submit(call);
            long limit = timeout > 0 ? timeout : timeoutSeconds;
            return limit > 0 ? future.get(limit, TimeUnit.SECONDS) : future.get();
        } catch (InterruptedException e) {
            if (future != null) future.cancel(true);
            Thread.currentThread().interrupt();
            return null;
        } catch (TimeoutException e) {
            if (future != null) future.cancel(true);
            log.warn("AI 调用超时，使用本地降级结果");
            return null;
        } catch (RejectedExecutionException e) {
            log.warn("AI 调用已达并发上限，使用本地降级结果");
            return null;
        } catch (ExecutionException e) {
            log.warn("AI 调用失败: {}", e.getCause() == null ? e.getMessage() : e.getCause().getMessage());
            return null;
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
