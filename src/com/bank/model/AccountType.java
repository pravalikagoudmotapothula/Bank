package com.bank.model;

import java.math.BigDecimal;

/**
 * Supported bank account types and their financial rules.
 */
public enum AccountType {
    SAVINGS("Savings", new BigDecimal("0.04"), new BigDecimal("500.00")),
    CHECKING("Checking", new BigDecimal("0.005"), BigDecimal.ZERO);

    private final String displayName;
    private final BigDecimal annualInterestRate;
    private final BigDecimal minimumBalance;

    AccountType(String displayName, BigDecimal annualInterestRate, BigDecimal minimumBalance) {
        this.displayName = displayName;
        this.annualInterestRate = annualInterestRate;
        this.minimumBalance = minimumBalance;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal getAnnualInterestRate() {
        return annualInterestRate;
    }

    public BigDecimal getMinimumBalance() {
        return minimumBalance;
    }
}
