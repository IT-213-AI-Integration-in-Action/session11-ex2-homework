package com.rik.rikkeipay.tool;

import org.springframework.stereotype.Component;

/**
 * Records whether the bank transfer tool was invoked during the current request.
 * Uses a ThreadLocal so each request (handled on its own thread in the blocking
 * WebMVC stack) observes only its own state without leaking across requests.
 */
@Component
public class ToolExecutionTracker {

    private final ThreadLocal<Boolean> executed = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public void markExecuted() {
        executed.set(Boolean.TRUE);
    }

    public boolean isExecuted() {
        return executed.get();
    }

    public void reset() {
        executed.remove();
    }
}