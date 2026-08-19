package com.rik.rikkeipay.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Core Banking transfer service (refactored).
 *
 * <p><b>FIX 1 - Self-Invocation:</b> the audit call now goes through the injected
 * {@link AuditLogService} <em>bean</em> instead of {@code this.writeAuditLog(...)}.
 * Spring AOP proxies intercept calls that enter a bean from outside. When a method
 * calls another {@code @Async} method via {@code this}, the call stays inside the same
 * object and never passes through the proxy, so {@code @Async} is ignored and the
 * 2-second audit write blocks the API thread. Calling the method on the separately
 * injected bean crosses the proxy boundary and {@code @Async} is honored.
 *
 * <p><b>FIX 2 - Thread context propagation:</b> the worker thread has its own empty
 * {@code SecurityContextHolder} ThreadLocal. Reading it would yield null and throw a
 * NullPointerException. The executor bean is wrapped in
 * {@code DelegatingSecurityContextAsyncTaskExecutor} so the caller's security context
 * is copied onto the worker thread before the task runs.
 */
@Service
public class BankTransactionService {

    private static final Logger log = LoggerFactory.getLogger(BankTransactionService.class);

    private final AuditLogService auditLogService;

    public BankTransactionService(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    public void executeTransfer(String toAccount, double amount) {
        // Core Banking business logic...
        log.info("Core Banking: Transferred {} to account {}", amount, toAccount);

        // FIX: call through the BEAN (proxy), so @Async is applied -> non-blocking.
        auditLogService.writeAuditLog(toAccount, amount);
    }
}