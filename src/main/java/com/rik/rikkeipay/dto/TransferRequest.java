package com.rik.rikkeipay.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.ai.tool.annotation.ToolParam;

import java.math.BigDecimal;

public record TransferRequest(
        @ToolParam(description = "ID of the logged-in user's source account from which the money will be deducted")
        @NotNull(message = "Sender account ID must not be null")
        @NotBlank(message = "Sender account ID must not be blank")
        @Size(min = 1, max = 36, message = "Sender account ID length must be between 1 and 36")
        String senderAccountId,

        @ToolParam(description = "Receiver bank account number, containing 8 to 20 digits")
        @NotNull(message = "Receiver account number must not be null")
        @NotBlank(message = "Receiver account number must not be blank")
        @Pattern(regexp = "\\d{8,20}", message = "Receiver account number must contain 8 to 20 digits")
        String receiverAccountNumber,

        @ToolParam(description = "Code of the receiving bank, e.g. VCB, TCB, MB. Must be one of the supported banks")
        @NotNull(message = "Bank code must not be null")
        @NotBlank(message = "Bank code must not be blank")
        @Pattern(
                regexp = "^(VCB|TCB|MB|VIB|VPB|ACB|BIDV|CTG|TPB|OCB|HDB|SACOM|EXIMBANK|SHB|SCB|NCB)$",
                message = "Bank code must be one of the supported banks: VCB, TCB, MB, VIB, VPB, ACB, BIDV, CTG, TPB, OCB, HDB, SACOM, EXIMBANK, SHB, SCB, NCB"
        )
        String bankCode,

        @ToolParam(description = "Transfer amount in VND, must be greater than 10,000 VND")
        @NotNull(message = "Amount must not be null")
        @DecimalMin(value = "10000", inclusive = false, message = "Amount must be greater than 10,000 VND")
        @Digits(integer = 18, fraction = 2, message = "Amount must have at most 18 integer digits and 2 decimal places")
        BigDecimal amount,

        @ToolParam(description = "Optional transfer content / description, maximum 255 characters")
        @Size(max = 255, message = "Description must not exceed 255 characters")
        String description
) {
}