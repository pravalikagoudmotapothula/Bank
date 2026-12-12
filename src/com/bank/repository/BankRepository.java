package com.bank.repository;

import com.bank.model.Account;

import java.util.Map;

/**
 * Persistence contract for storing and loading bank accounts and sequence state.
 */
public interface BankRepository {

    record BankSnapshot(long nextAccountSequence, Map<String, Account> accounts) {
    }

    BankSnapshot load();

    void save(BankSnapshot snapshot);
}
