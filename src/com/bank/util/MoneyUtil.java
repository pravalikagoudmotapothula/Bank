package com.bank.util;

import com.bank.exception.InvalidAmountException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Utility helpers for currency normalization, parsing, and formatting.
 */
public final class MoneyUtil {
    private static final int SCALE = 2;

    private MoneyUtil() {
    }

    public static BigDecimal normalize(BigDecimal amount) {
        if (amount == null) {
            throw new InvalidAmountException("Amount must not be null.");
        }
        return amount.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal parsePositive(String raw) {
        BigDecimal parsed = parseNonNegative(raw);
        if (parsed.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero.");
        }
        return parsed;
    }

    public static BigDecimal parseNonNegative(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidAmountException("Amount must not be empty.");
        }
        try {
            BigDecimal value = new BigDecimal(raw.trim());
            if (value.scale() > SCALE) {
                throw new InvalidAmountException("Amount cannot have more than 2 decimal places.");
            }
            if (value.compareTo(BigDecimal.ZERO) < 0) {
                throw new InvalidAmountException("Amount cannot be negative.");
            }
            return normalize(value);
        } catch (NumberFormatException ex) {
            throw new InvalidAmountException("Invalid monetary amount: " + raw.trim());
        }
    }

    public static String format(BigDecimal amount) {
        NumberFormat formatter = NumberFormat.getCurrencyInstance(Locale.US);
        return formatter.format(normalize(amount));
    }
}
