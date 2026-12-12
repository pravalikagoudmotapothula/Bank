package com.bank.exception;

/**
 * Thrown when an account lacks sufficient funds (or would drop below minimum balance).
 */
public class InsufficientFundsException extends BankingException {
    public InsufficientFundsException(String message) {
        super(message);
    }
}
