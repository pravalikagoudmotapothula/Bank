package com.bank.exception;

/**
 * Thrown when a monetary amount or input parameter violates domain constraints.
 */
public class InvalidAmountException extends BankingException {
    public InvalidAmountException(String message) {
        super(message);
    }
}
