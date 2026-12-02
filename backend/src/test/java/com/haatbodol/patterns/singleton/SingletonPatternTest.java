package com.haatbodol.patterns.singleton;

import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Component;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingletonPatternTest {

    @Test
    void databasePoolAndAutoDropSchedulerEnforcePrivateConstructors() {
        Constructor<?>[] poolConstructors = DatabasePool.class.getDeclaredConstructors();
        assertEquals(1, poolConstructors.length);
        assertTrue(Modifier.isPrivate(poolConstructors[0].getModifiers()));

        Constructor<?>[] schedulerConstructors = AutoDropScheduler.class.getDeclaredConstructors();
        assertEquals(1, schedulerConstructors.length);
        assertTrue(Modifier.isPrivate(schedulerConstructors[0].getModifiers()));
        assertFalse(AutoDropScheduler.class.isAnnotationPresent(Component.class));
    }

    @Test
    void autoDropSchedulerReturnsSameSingletonInstanceConcurrently() throws InterruptedException {
        AutoDropScheduler first = AutoDropScheduler.getInstance();
        AutoDropScheduler second = AutoDropScheduler.getInstance();
        assertNotNull(first);
        assertSame(first, second);
        assertThrows(CloneNotSupportedException.class, first::clone);

        int threadCount = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);
        Set<AutoDropScheduler> instances = Collections.newSetFromMap(new ConcurrentHashMap<>());

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    instances.add(AutoDropScheduler.getInstance());
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        assertTrue(done.await(5, TimeUnit.SECONDS));
        executor.shutdownNow();

        assertEquals(1, instances.size());
        assertTrue(instances.contains(first));
    }

    @Test
    void databasePoolReturnsSameSingletonInstance() {
        DatabasePool first = DatabasePool.getInstance();
        DatabasePool second = DatabasePool.getInstance();
        assertNotNull(first);
        assertSame(first, second);
        assertSame(first.getDataSource(), second.getDataSource());
        assertThrows(CloneNotSupportedException.class, first::clone);
    }
}
