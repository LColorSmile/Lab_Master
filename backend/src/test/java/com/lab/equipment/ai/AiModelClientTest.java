package com.lab.equipment.ai;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class AiModelClientTest {
    private final AiModelClient client = new AiModelClient(mock(ChatModel.class));

    @AfterEach
    void stopThreads() { client.shutdown(); }

    @Test
    void returnsSuccessfulResponse() {
        assertEquals("result", client.execute(() -> "result", 1));
    }

    @Test
    void failedCallReturnsFallbackSignal() {
        assertNull(client.execute(() -> { throw new IllegalStateException("unavailable"); }, 1));
    }

    @Test
    void timeoutInterruptsWork() throws Exception {
        CountDownLatch interrupted = new CountDownLatch(1);
        assertNull(client.execute(() -> {
            try { new CountDownLatch(1).await(); }
            catch (InterruptedException e) { interrupted.countDown(); throw e; }
            return "unexpected";
        }, 1));
        assertTrue(interrupted.await(2, TimeUnit.SECONDS));
    }

    @Test
    void saturatedPoolDoesNotRunWorkOnRequestThread() {
        ExecutorService executor = (ExecutorService) ReflectionTestUtils.getField(client, "executor");
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean executed = new AtomicBoolean();
        try {
            for (int i = 0; i < 80; i++) executor.execute(() -> {
                try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertNull(client.execute(() -> {
                executed.set(true);
                return "unexpected";
            }, 1)));
            assertFalse(executed.get());
        } finally {
            release.countDown();
        }
    }
}
