package com.bank.model;

import com.bank.util.MoneyUtil;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Domain model representing a customer bank account and its transaction history.
 */
public class Account {
    private final String accountNumber;
    private final String holderName;
    private final AccountType accountType;
    private final LocalDateTime createdAt;
    private String pinSalt;
    private String pinHash;
    private BigDecimal balance;
    private boolean active;
    private final List<Transaction> transactions;

    public Account(
            String accountNumber,
            String holderName,
            AccountType accountType,
            String pinSalt,
            String pinHash,
            BigDecimal initialBalance,
            LocalDateTime createdAt,
            boolean active
    ) {
        this.accountNumber = Objects.requireNonNull(accountNumber, "Account number must not be null");
        this.holderName = Objects.requireNonNull(holderName, "Holder name must not be null");
        this.accountType = Objects.requireNonNull(accountType, "Account type must not be null");
        this.pinSalt = Objects.requireNonNull(pinSalt, "PIN salt must not be null");
        this.pinHash = Objects.requireNonNull(pinHash, "PIN hash must not be null");
        this.balance = MoneyUtil.normalize(Objects.requireNonNull(initialBalance, "Initial balance must not be null"));
        this.createdAt = Objects.requireNonNull(createdAt, "Created timestamp must not be null");
        this.active = active;
        this.transactions = new ArrayList<>();
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public String getHolderName() {
        return holderName;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public String getPinSalt() {
        return pinSalt;
    }

    public String getPinHash() {
        return pinHash;
    }

    public void updatePin(String newSalt, String newHash) {
        this.pinSalt = Objects.requireNonNull(newSalt, "PIN salt must not be null");
        this.pinHash = Objects.requireNonNull(newHash, "PIN hash must not be null");
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal newBalance) {
        this.balance = MoneyUtil.normalize(Objects.requireNonNull(newBalance, "Balance must not be null"));
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void addTransaction(Transaction transaction) {
        this.transactions.add(Objects.requireNonNull(transaction, "Transaction must not be null"));
    }

    public List<Transaction> getTransactions() {
        return Collections.unmodifiableList(transactions);
    }
}
