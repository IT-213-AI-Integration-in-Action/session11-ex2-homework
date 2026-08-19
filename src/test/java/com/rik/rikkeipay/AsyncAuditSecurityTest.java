package com.rik.rikkeipay;

import com.rik.rikkeipay.audit.AuditLogService;
import com.rik.rikkeipay.audit.BankTransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Demonstrates the two fixes of Bai 5:
 * <ul>
 *   <li>the audit write no longer blocks the API thread (async via proxy), and</li>
 *   <li>the SecurityContext of the calling thread is propagated to the pool thread
 *       (DelegatingSecurityContextAsyncTaskExecutor), so the audit log can read the
 *       authenticated user without a NullPointerException.</li>
 * </ul>
 */
@SpringBootTest
class AsyncAuditSecurityTest {

    @Autowired
    private BankTransactionService bankTransactionService;

    @Autowired
    private AuditLogService auditLogService;

    @Test
    void auditIsAsyncAndSecurityContextIsPropagated() throws Exception {
        // Simulate an authenticated API request thread.
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                "customer001", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        SecurityContextHolder.setContext(context);

        long start = System.nanoTime();
        bankTransactionService.executeTransfer("12345678901234567890", 100_000);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        // FIX 1 proof: @Async honored -> executeTransfer returns in well under the 2s
        // audit sleep. (Original buggy code blocked ~2000ms because self-invocation
        // bypassed the proxy.)
        assertThat(elapsedMs).as("executeTransfer must NOT block on the 2s audit write")
                .isLessThan(1500);

        // Wait for the async audit write to finish (it sleeps 2000ms).
        long deadline = System.currentTimeMillis() + 5_000;
        while (auditLogService.getAuditRecords().isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }

        // FIX 2 proof: the worker thread saw the caller's SecurityContext.
        assertThat(auditLogService.getAuditRecords()).isNotEmpty();
        String record = auditLogService.getAuditRecords().get(0);
        assertThat(record)
                .as("audit must run on a pool thread with the propagated user")
                .contains("user=customer001")
                .contains("to=12345678901234567890")
                .contains("amount=100000")
                .contains("thread=audit-async-");
    }
}