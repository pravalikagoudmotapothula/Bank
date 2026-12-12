package com.bank.exception;

/**
 * Thrown when a referenced account number does not exist or is inactive.
 */
public class AccountNotFoundException extends BankingException {
    public AccountNotFoundException(String message) {
        super(message);
    }
}
