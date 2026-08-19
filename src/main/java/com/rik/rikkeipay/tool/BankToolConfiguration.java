package com.rik.rikkeipay.tool;

import com.rik.rikkeipay.dto.TransferRequest;
import com.rik.rikkeipay.dto.TransferResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Function;

/**
 * Registers the Core Banking "bank transfer" operation as a Spring AI Tool (Function Bean)
 * so that the LLM can invoke it automatically during a conversation.
 */
@Configuration
public class BankToolConfiguration {

    private static final Logger log = LoggerFactory.getLogger(BankToolConfiguration.class);

    /**
     * Simulated balance of the logged-in user's source account (VND).
     * In a real system this would be read from Core Banking.
     */
    private static final BigDecimal SIMULATED_BALANCE = new BigDecimal("5000000");

    /**
     * The Tool Function bean. Spring AI advertises it to the LLM together with the
     * {@code @Tool} metadata below (name + detailed description).
     */
    @Bean(name = "bankTransferTool")
    @Tool(
            name = "bankTransferTool",
            description = "Execute a real-time bank transfer (chuyen khoan) within RikkeiPay Core Banking. "
                    + "The transfer amount is deducted from the logged-in user's source account (senderAccountId) "
                    + "and credited to the receiver account (receiverAccountNumber) at the receiving bank (bankCode). "
                    + "Call this tool ONLY after the user has clearly confirmed all transfer details: "
                    + "receiver account number (8-20 digits), receiving bank code (e.g. VCB, TCB, MB, VIB, VPB, ACB, BIDV, CTG, TPB, OCB, HDB, SACOM, EXIMBANK, SHB, SCB, NCB), "
                    + "transfer amount in VND (must be greater than 10,000) and an optional description. "
                    + "Returns a TransferResponse with status SUCCESS and a unique transactionId when the source account "
                    + "has sufficient balance, otherwise status FAILED with a human-readable error message."
    )
    public Function<TransferRequest, TransferResponse> bankTransferTool() {
        return request -> {
            log.info("Processing transfer request: sender=[{}], receiver=[{}] at [{}], amount=[{} VND]",
                    request.senderAccountId(), request.receiverAccountNumber(),
                    request.bankCode(), request.amount());

            if (request.amount().compareTo(SIMULATED_BALANCE) > 0) {
                log.warn("Transfer FAILED: requested [{}] VND exceeds simulated balance [{}] VND",
                        request.amount(), SIMULATED_BALANCE);
                return TransferResponse.failed("Transfer failed: insufficient balance. "
                        + "Your current available balance is " + SIMULATED_BALANCE + " VND.");
            }

            String transactionId = UUID.randomUUID().toString();
            log.info("Transfer SUCCESS: transactionId=[{}]", transactionId);
            return TransferResponse.success(transactionId,
                    "Transfer of " + request.amount() + " VND to account " + request.receiverAccountNumber()
                            + " (" + request.bankCode() + ") completed successfully.");
        };
    }

    /**
     * Wraps the Function bean into a Spring AI {@link ToolCallback} so it is picked up
     * automatically by the {@code ToolCallingAutoConfiguration} and wired into the
     * {@code ToolCallingManager} used by {@code ChatClient}. The description below is the
     * metadata (tool + parameter descriptions) advertised to the LLM.
     */
    @Bean
    public ToolCallback bankTransferToolCallback(Function<TransferRequest, TransferResponse> bankTransferTool,
                                                 ToolExecutionTracker tracker) {
        return FunctionToolCallback.builder("bankTransferTool", (TransferRequest request, ToolContext toolContext) -> {
                    tracker.markExecuted();
                    return bankTransferTool.apply(request);
                })
                .description("Perform a bank transfer (chuyen khoan) from the logged-in user's account to a receiver "
                        + "account at a supported bank. Parameters: senderAccountId (source account ID), "
                        + "receiverAccountNumber (recipient account number, 8-20 digits), bankCode (receiving bank "
                        + "code among VCB, TCB, MB, VIB, VPB, ACB, BIDV, CTG, TPB, OCB, HDB, SACOM, EXIMBANK, SHB, SCB, "
                        + "NCB), amount (in VND, greater than 10,000), description (optional transfer content). "
                        + "Returns SUCCESS with a transactionId when the source account has enough balance, otherwise FAILED.")
                .inputType(TransferRequest.class)
                .build();
    }
}