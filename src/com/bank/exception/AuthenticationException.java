package com.bank.exception;

/**
 * Thrown when account PIN verification fails.
 */
public class AuthenticationException extends BankingException {
    public AuthenticationException(String message) {
        super(message);
    }
}
