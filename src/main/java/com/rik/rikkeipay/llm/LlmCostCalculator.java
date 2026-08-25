package com.rik.rikkeipay.llm;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public class LlmCostCalculator {
    // gemini-2.5-flash
    private static final BigDecimal INPUT_RATE_PER_MILLION = new BigDecimal("0.075");
    private static final BigDecimal OUTPUT_RATE_PER_MILLION = new BigDecimal("0.300");
    private static final BigDecimal ONE_MILLION = new BigDecimal("1000000");

    public BigDecimal calculateCost(long inputTokens, long outputTokens, String model) {
        if (!"gemini-2.5-flash".equalsIgnoreCase(model)) {
            // For this exercise, we only implement rates for gemini-2.5-flash
            throw new IllegalArgumentException("Unsupported model: " + model);
        }

        BigDecimal inputCost = new BigDecimal(inputTokens)
                .multiply(INPUT_RATE_PER_MILLION)
                .divide(ONE_MILLION, 8, RoundingMode.HALF_UP);

        BigDecimal outputCost = new BigDecimal(outputTokens)
                .multiply(OUTPUT_RATE_PER_MILLION)
                .divide(ONE_MILLION, 8, RoundingMode.HALF_UP);

        return inputCost.add(outputCost).setScale(8, RoundingMode.HALF_UP);
    }

    public String formatCost(BigDecimal cost) {
        if (cost == null) return ".00000000";
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        DecimalFormat df = new DecimalFormat(".00000000", symbols);
        return df.format(cost.setScale(8, RoundingMode.HALF_UP));
    }
}
