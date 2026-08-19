package com.rik.rikkeipay.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.task.DelegatingSecurityContextAsyncTaskExecutor;

import java.lang.reflect.Method;
import java.util.concurrent.Executor;

/**
 * Async execution configuration that is SECURITY-CONTEXT AWARE.
 *
 * <p>Why a plain {@code ThreadPoolTaskExecutor} is not enough: every thread in a pool
 * has its own {@code SecurityContextHolder} ThreadLocal which is EMPTY when the thread
 * starts. An {@code @Async} audit method running on a pool thread would therefore see
 * {@code null} authentication and throw a NullPointerException.
 *
 * <p>Solution: {@link DelegatingSecurityContextAsyncTaskExecutor}. It wraps every task
 * submitted to the underlying pool in a {@code DelegatingSecurityContextRunnable} that:
 * <ol>
 *   <li>captures the {@code SecurityContextHolder} of the thread that submits the task
 *       (i.e. the authenticated API request thread),</li>
 *   <li>installs it on the worker thread before the task body runs,</li>
 *   <li>restores/clears the worker thread context afterwards (no leakage between tasks).
 *   </ol>
 *
 * <p>{@link #getAsyncExecutor()} (AsyncConfigurer) makes this executor the default for
 * every {@code @Async} method, and the {@code auditTaskExecutor} bean name is also used
 * explicitly via {@code @Async("auditTaskExecutor")} in {@code AuditLogService}.
 */
@Configuration
@EnableAsync
public class AsyncSecurityConfig implements AsyncConfigurer {

    private static final Logger log = LoggerFactory.getLogger(AsyncSecurityConfig.class);

    @Override
    public Executor getAsyncExecutor() {
        return auditTaskExecutor();
    }

    @Bean(name = "auditTaskExecutor")
    public Executor auditTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("audit-async-");
        executor.initialize();

        // Wrap the raw pool so the caller's SecurityContext is propagated to pool threads.
        return new DelegatingSecurityContextAsyncTaskExecutor(executor);
    }

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return new AsyncUncaughtExceptionHandler() {
            @Override
            public void handleUncaughtException(Throwable ex, Method method, Object... params) {
                log.error("Async method [{}] threw an uncaught exception", method.getName(), ex);
            }
        };
    }
}