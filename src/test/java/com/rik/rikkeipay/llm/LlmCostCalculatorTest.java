package com.rik.rikkeipay.llm;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LlmCostCalculatorTest {

    private final LlmCostCalculator calculator = new LlmCostCalculator();
    private final String MODEL = "gemini-2.5-flash";

    @Test
    void testCalculateCost_SmallUsage() {
        // Test case 1: input=15000, output=1200
        // Input Cost: 15,000 * 0.075 / 1,000,000 = 0.00112500
        // Output Cost: 1,200 * 0.300 / 1,000,000 = 0.00036000
        // Total = 0.00148500
        long inputTokens = 15000;
        long outputTokens = 1200;

        BigDecimal expectedCost = new BigDecimal("0.00148500");
        BigDecimal actualCost = calculator.calculateCost(inputTokens, outputTokens, MODEL);

        assertEquals(0, expectedCost.compareTo(actualCost), "Cost calculation failed for small usage");
        assertEquals(".00148500", calculator.formatCost(actualCost));
    }

    @Test
    void testCalculateCost_LargeUsage() {
        // Test case 2: input=250000, output=45000
        // Input Cost: 250,000 * 0.075 / 1,000,000 = 0.01875000
        // Output Cost: 45,000 * 0.300 / 1,000,000 = 0.01350000
        // Total = 0.03225000
        long inputTokens = 250000;
        long outputTokens = 45000;

        BigDecimal expectedCost = new BigDecimal("0.03225000");
        BigDecimal actualCost = calculator.calculateCost(inputTokens, outputTokens, MODEL);

        assertEquals(0, expectedCost.compareTo(actualCost), "Cost calculation failed for large usage");
        assertEquals(".03225000", calculator.formatCost(actualCost));
    }
}
