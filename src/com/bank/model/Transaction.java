package com.bank.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Immutable ledger entry representing a single financial transaction.
 */
public record Transaction(
        String id,
        String accountNumber,
        TransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        LocalDateTime timestamp,
        String description,
        String relatedAccountNumber
) {
    public Transaction {
        Objects.requireNonNull(id, "Transaction ID must not be null");
        Objects.requireNonNull(accountNumber, "Account number must not be null");
        Objects.requireNonNull(type, "Transaction type must not be null");
        Objects.requireNonNull(amount, "Amount must not be null");
        Objects.requireNonNull(balanceAfter, "Balance after must not be null");
        Objects.requireNonNull(timestamp, "Timestamp must not be null");
        description = description == null ? "" : description;
        relatedAccountNumber = relatedAccountNumber == null ? "" : relatedAccountNumber;
    }
}
