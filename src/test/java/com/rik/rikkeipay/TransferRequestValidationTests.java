package com.rik.rikkeipay;

import com.rik.rikkeipay.dto.TransferRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransferRequestValidationTests {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    @Test
    void invalidRequestIsBlockedByValidation() {
        TransferRequest request = new TransferRequest(
                null,                                  // senderAccountId: null -> violated
                "",                                    // receiverAccountNumber: blank -> violated
                "XYZ",                                 // bankCode: not in valid list -> violated
                new BigDecimal("5000"),                // amount: 5,000 VND <= 10,000 VND -> violated
                "chuyen khoan"
        );

        Set<ConstraintViolation<TransferRequest>> violations = validator.validate(request);

        System.out.println("=== INVALID REQUEST ===");
        System.out.println(request);
        System.out.println("=== VALIDATION RESULT ===");
        System.out.println("Violations count: " + violations.size());
        violations.forEach(v -> System.out.println("  [BLOCKED] " + v.getPropertyPath() + " -> " + v.getMessage()));

        assertFalse(violations.isEmpty(), "Invalid request must be rejected by validation");
        assertTrue(violations.size() >= 4, "Expected at least 4 constraint violations");
    }

    @Test
    void validRequestPassesValidation() {
        TransferRequest request = new TransferRequest(
                "ACC-0001",
                "12345678901234567890",
                "VCB",
                new BigDecimal("150000"),
                "chuyen tien luong"
        );

        Set<ConstraintViolation<TransferRequest>> violations = validator.validate(request);

        System.out.println("=== VALID REQUEST ===");
        System.out.println(request);
        System.out.println("=== VALIDATION RESULT ===");
        System.out.println("Violations count: " + violations.size());

        assertTrue(violations.isEmpty(), "Valid request must pass validation");
    }
}