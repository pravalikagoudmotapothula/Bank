package com.bank.repository;

import com.bank.exception.BankingException;
import com.bank.model.Account;
import com.bank.model.AccountType;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java UTF-8 file repository with atomic temp-file replacement.
 */
public class FileBankRepository implements BankRepository {
    private static final String HEADER = "BANKDB|v1";
    private static final long DEFAULT_START_SEQUENCE = 100001L;

    private final Path storagePath;

    public FileBankRepository(Path storagePath) {
        this.storagePath = storagePath;
    }

    @Override
    public BankSnapshot load() {
        if (!Files.exists(storagePath)) {
            return new BankSnapshot(DEFAULT_START_SEQUENCE, new LinkedHashMap<>());
        }

        long nextSequence = DEFAULT_START_SEQUENCE;
        Map<String, Account> accounts = new LinkedHashMap<>();

        try (BufferedReader reader = Files.newBufferedReader(storagePath, StandardCharsets.UTF_8)) {
            String firstLine = reader.readLine();
            if (firstLine == null || firstLine.isBlank()) {
                return new BankSnapshot(DEFAULT_START_SEQUENCE, new LinkedHashMap<>());
            }
            if (!HEADER.equals(firstLine.trim())) {
                throw new BankingException("Unsupported bank database header: " + firstLine);
            }

            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split("\\|", -1);
                switch (parts[0]) {
                    case "SEQ" -> {
                        if (parts.length < 2) {
                            throw new BankingException("Corrupt SEQ record in bank database.");
                        }
                        nextSequence = Long.parseLong(parts[1]);
                    }
                    case "ACC" -> {
                        if (parts.length < 9) {
                            throw new BankingException("Corrupt ACC record in bank database.");
                        }
                        Account account = new Account(
                                parts[1],
                                decode(parts[2]),
                                AccountType.valueOf(parts[3]),
                                parts[4],
                                parts[5],
                                new BigDecimal(parts[6]),
                                LocalDateTime.parse(parts[7]),
                                Boolean.parseBoolean(parts[8])
                        );
                        accounts.put(account.getAccountNumber(), account);
                    }
                    case "TXN" -> {
                        if (parts.length < 9) {
                            throw new BankingException("Corrupt TXN record in bank database.");
                        }
                        Transaction txn = new Transaction(
                                parts[1],
                                parts[2],
                                TransactionType.valueOf(parts[3]),
                                new BigDecimal(parts[4]),
                                new BigDecimal(parts[5]),
                                LocalDateTime.parse(parts[6]),
                                decode(parts[7]),
                                parts[8]
                        );
                        Account owner = accounts.get(txn.accountNumber());
                        if (owner == null) {
                            throw new BankingException("Orphan transaction for account: " + txn.accountNumber());
                        }
                        owner.addTransaction(txn);
                    }
                    default -> throw new BankingException("Unknown record type in bank database: " + parts[0]);
                }
            }
            return new BankSnapshot(nextSequence, accounts);
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof BankingException bankingEx) {
                throw bankingEx;
            }
            throw new BankingException("Failed to load bank data from " + storagePath, ex);
        }
    }

    @Override
    public void save(BankSnapshot snapshot) {
        try {
            Path parent = storagePath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempFile = Files.createTempFile(parent, "bank-", ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
                writer.write(HEADER);
                writer.newLine();
                writer.write("SEQ|" + snapshot.nextAccountSequence());
                writer.newLine();

                for (Account account : snapshot.accounts().values()) {
                    writer.write(String.join("|",
                            "ACC",
                            account.getAccountNumber(),
                            encode(account.getHolderName()),
                            account.getAccountType().name(),
                            account.getPinSalt(),
                            account.getPinHash(),
                            account.getBalance().toPlainString(),
                            account.getCreatedAt().toString(),
                            Boolean.toString(account.isActive())
                    ));
                    writer.newLine();

                    List<Transaction> txns = account.getTransactions();
                    for (Transaction txn : txns) {
                        writer.write(String.join("|",
                                "TXN",
                                txn.id(),
                                txn.accountNumber(),
                                txn.type().name(),
                                txn.amount().toPlainString(),
                                txn.balanceAfter().toPlainString(),
                                txn.timestamp().toString(),
                                encode(txn.description()),
                                txn.relatedAccountNumber()
                        ));
                        writer.newLine();
                    }
                }
            }

            try {
                Files.move(tempFile, storagePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, storagePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new BankingException("Failed to save bank data to " + storagePath, ex);
        }
    }

    private static String encode(String value) {
        return Base64.getEncoder().encodeToString((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String base64) {
        return new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
    }
}
