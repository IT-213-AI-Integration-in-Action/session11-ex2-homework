package com.rik.rikkeipay.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Dedicated Audit Log service.
 *
 * <p>The {@code @Async} method is defined in its OWN Spring bean. This is the crucial
 * difference from the original code: Spring AOP (which implements {@code @Async} via a
 * JDK/CGLIB proxy) can only intercept calls that go <em>through the proxy</em>. Calls
 * made internally with {@code this.writeAuditLog(...)} from inside the same bean bypass
 * the proxy, so {@code @Async} is silently ignored and the method runs synchronously.
 *
 * <p>Because {@link BankTransactionService} holds a reference to this bean and calls the
 * method on it, the call crosses the proxy boundary and {@code @Async} is honored: the
 * work is submitted to the {@code auditTaskExecutor} thread pool and returns immediately.
 *
 * <p>The SecurityContext is read on the worker thread. It is only non-null because the
 * executor bean is wrapped in {@code DelegatingSecurityContextAsyncTaskExecutor}, which
 * copies the {@code SecurityContextHolder} of the submitting thread into the worker
 * thread before the task starts.
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    /**
     * In-memory stand-in for the Audit Log table (simulates the async DB write so the
     * test can assert what was recorded without a real database).
     */
    private final ConcurrentLinkedQueue<String> auditRecords = new ConcurrentLinkedQueue<>();

    /**
     * Writes the audit record asynchronously on the {@code auditTaskExecutor} pool.
     * The {@code @Async("auditTaskExecutor")} qualifier binds it to the security-context
     * aware executor defined in {@code AsyncSecurityConfig}.
     */
    @Async("auditTaskExecutor")
    public void writeAuditLog(String toAccount, double amount) {
        // NOTE: this code runs on a POOL THREAD, NOT on the API request thread.
        String currentUser = SecurityContextHolder.getContext().getAuthentication().getName();
        String threadName = Thread.currentThread().getName();
        log.info("Audit log: transaction initiated by user {} on thread {}", currentUser, threadName);

        // Simulate a slow Audit Log write (2 seconds).
        try {
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Audit log interrupted", e);
        }

        auditRecords.add(String.format("user=%s to=%s amount=%.0f thread=%s", currentUser, toAccount, amount, threadName));
        log.info("Audit log successfully written to database for transaction to {}", toAccount);
    }

    /** Read-only snapshot of everything recorded so far (for tests/demo). */
    public List<String> getAuditRecords() {
        return new ArrayList<>(auditRecords);
    }
}