package com.rik.rikkeipay;

import com.rik.rikkeipay.dto.TransferRequest;
import com.rik.rikkeipay.dto.TransferResponse;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class BankTransferToolTests {

    @Autowired
    private Function<TransferRequest, TransferResponse> bankTransferTool;

    @Autowired
    private ToolCallback bankTransferToolCallback;

    @Test
    void bankTransferToolBeanIsRegistered() {
        System.out.println("=== TOOL REGISTRATION ===");
        System.out.println("Function bean bankTransferTool: " + bankTransferTool);
        System.out.println("ToolCallback bean: " + bankTransferToolCallback);
        System.out.println("Tool definition name: " + bankTransferToolCallback.getToolDefinition().name());
        System.out.println("Tool description: " + bankTransferToolCallback.getToolDefinition().description());
        System.out.println("Tool input schema: " + bankTransferToolCallback.getToolDefinition().inputSchema());

        assertNotNull(bankTransferTool, "Function bean must be registered");
        assertNotNull(bankTransferToolCallback, "ToolCallback bean must be registered");
        assertEquals("bankTransferTool", bankTransferToolCallback.getToolDefinition().name());
        assertTrue(bankTransferToolCallback.getToolDefinition().description().contains("bank transfer"));
    }

    @Test
    void transferSucceedsWhenBalanceIsSufficient() {
        TransferRequest request = new TransferRequest(
                "ACC-0001",
                "12345678901234567890",
                "VCB",
                new BigDecimal("150000"),
                "chuyen tien luong"
        );

        System.out.println("=== EXECUTE TOOL (SUCCESS CASE) ===");
        TransferResponse response = bankTransferTool.apply(request);

        System.out.println("Request  : " + request);
        System.out.println("Response : " + response);

        assertEquals(TransferResponse.TransferStatus.SUCCESS, response.status());
        assertNotNull(response.transactionId());
    }

    @Test
    void transferFailsWhenBalanceIsInsufficient() {
        TransferRequest request = new TransferRequest(
                "ACC-0001",
                "12345678901234567890",
                "TCB",
                new BigDecimal("50000000"),
                "mua xe"
        );

        System.out.println("=== EXECUTE TOOL (INSUFFICIENT BALANCE) ===");
        TransferResponse response = bankTransferTool.apply(request);

        System.out.println("Request  : " + request);
        System.out.println("Response : " + response);

        assertEquals(TransferResponse.TransferStatus.FAILED, response.status());
        assertTrue(response.message().toLowerCase().contains("insufficient"));
    }
}