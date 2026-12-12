package com.bank.service;

import com.bank.exception.AccountNotFoundException;
import com.bank.exception.AuthenticationException;
import com.bank.exception.BankingException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.InvalidAmountException;
import com.bank.model.Account;
import com.bank.model.AccountType;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.repository.BankRepository;
import com.bank.util.MoneyUtil;
import com.bank.util.SecurityUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Core banking service encapsulating account lifecycle, transfers, interest, and persistence.
 */
public class BankService {
    private static final BigDecimal MONTHS_IN_YEAR = new BigDecimal("12");

    private final BankRepository repository;
    private final Map<String, Account> accounts;
    private long nextAccountSequence;

    public BankService(BankRepository repository) {
        this.repository = Objects.requireNonNull(repository, "Repository must not be null");
        BankRepository.BankSnapshot snapshot = repository.load();
        this.nextAccountSequence = snapshot.nextAccountSequence();
        this.accounts = snapshot.accounts();
    }

    public record AccountOverview(
            String accountNumber,
            String holderName,
            AccountType accountType,
            BigDecimal balance,
            boolean active,
            LocalDateTime createdAt
    ) {
    }

    public synchronized AccountOverview createAccount(
            String holderName,
            String pin,
            AccountType accountType,
            BigDecimal initialDeposit
    ) {
        if (holderName == null || holderName.isBlank()) {
            throw new BankingException("Account holder name must not be empty.");
        }
        if (accountType == null) {
            throw new BankingException("Account type must be specified.");
        }
        SecurityUtil.validatePinFormat(pin);

        BigDecimal normalizedDeposit = MoneyUtil.normalize(initialDeposit);
        if (normalizedDeposit.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidAmountException("Initial deposit cannot be negative.");
        }
        if (normalizedDeposit.compareTo(accountType.getMinimumBalance()) < 0) {
            throw new InvalidAmountException(
                    accountType.getDisplayName() + " accounts require a minimum opening balance of "
                            + MoneyUtil.format(accountType.getMinimumBalance()) + "."
            );
        }

        String accountNumber = generateAccountNumber();
        String salt = SecurityUtil.generateSalt();
        String hash = SecurityUtil.hashPin(pin, salt);
        LocalDateTime now = LocalDateTime.now();

        Account account = new Account(
                accountNumber,
                holderName.trim(),
                accountType,
                salt,
                hash,
                normalizedDeposit,
                now,
                true
        );

        if (normalizedDeposit.compareTo(BigDecimal.ZERO) > 0) {
            account.addTransaction(new Transaction(
                    newTransactionId(),
                    accountNumber,
                    TransactionType.DEPOSIT,
                    normalizedDeposit,
                    normalizedDeposit,
                    now,
                    "Opening deposit",
                    ""
            ));
        }

        accounts.put(accountNumber, account);
        persist();
        return toOverview(account);
    }

    public synchronized AccountOverview authenticate(String accountNumber, String pin) {
        Account account = requireVerifiedActiveAccount(accountNumber, pin);
        return toOverview(account);
    }

    public synchronized AccountOverview deposit(String accountNumber, BigDecimal amount, String note) {
        Account account = requireActiveAccount(accountNumber);
        BigDecimal normalizedAmount = requirePositiveAmount(amount);

        BigDecimal newBalance = account.getBalance().add(normalizedAmount);
        account.setBalance(newBalance);
        account.addTransaction(new Transaction(
                newTransactionId(),
                account.getAccountNumber(),
                TransactionType.DEPOSIT,
                normalizedAmount,
                newBalance,
                LocalDateTime.now(),
                normalizeNote(note, "Cash deposit"),
                ""
        ));

        persist();
        return toOverview(account);
    }

    public synchronized AccountOverview withdraw(String accountNumber, String pin, BigDecimal amount, String note) {
        Account account = requireVerifiedActiveAccount(accountNumber, pin);
        BigDecimal normalizedAmount = requirePositiveAmount(amount);

        ensureSufficientBalanceAfterDebit(account, normalizedAmount);

        BigDecimal newBalance = account.getBalance().subtract(normalizedAmount);
        account.setBalance(newBalance);
        account.addTransaction(new Transaction(
                newTransactionId(),
                account.getAccountNumber(),
                TransactionType.WITHDRAWAL,
                normalizedAmount,
                newBalance,
                LocalDateTime.now(),
                normalizeNote(note, "Cash withdrawal"),
                ""
        ));

        persist();
        return toOverview(account);
    }

    public synchronized AccountOverview transfer(
            String fromAccountNumber,
            String pin,
            String toAccountNumber,
            BigDecimal amount,
            String note
    ) {
        Account source = requireVerifiedActiveAccount(fromAccountNumber, pin);
        Account target = requireActiveAccount(toAccountNumber);

        if (source.getAccountNumber().equals(target.getAccountNumber())) {
            throw new BankingException("Cannot transfer funds to the same account.");
        }

        BigDecimal normalizedAmount = requirePositiveAmount(amount);
        ensureSufficientBalanceAfterDebit(source, normalizedAmount);

        LocalDateTime now = LocalDateTime.now();
        String description = normalizeNote(note, "Funds transfer");

        BigDecimal newSourceBalance = source.getBalance().subtract(normalizedAmount);
        BigDecimal newTargetBalance = target.getBalance().add(normalizedAmount);

        source.setBalance(newSourceBalance);
        target.setBalance(newTargetBalance);

        source.addTransaction(new Transaction(
                newTransactionId(),
                source.getAccountNumber(),
                TransactionType.TRANSFER_OUT,
                normalizedAmount,
                newSourceBalance,
                now,
                description + " (to " + target.getAccountNumber() + ")",
                target.getAccountNumber()
        ));

        target.addTransaction(new Transaction(
                newTransactionId(),
                target.getAccountNumber(),
                TransactionType.TRANSFER_IN,
                normalizedAmount,
                newTargetBalance,
                now,
                description + " (from " + source.getAccountNumber() + ")",
                source.getAccountNumber()
        ));

        persist();
        return toOverview(source);
    }

    public synchronized BigDecimal applyMonthlyInterest(String accountNumber, String pin) {
        Account account = requireVerifiedActiveAccount(accountNumber, pin);
        BigDecimal annualRate = account.getAccountType().getAnnualInterestRate();
        BigDecimal monthlyInterest = account.getBalance()
                .multiply(annualRate)
                .divide(MONTHS_IN_YEAR, 2, RoundingMode.HALF_UP);

        if (monthlyInterest.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal newBalance = account.getBalance().add(monthlyInterest);
            account.setBalance(newBalance);
            account.addTransaction(new Transaction(
                    newTransactionId(),
                    account.getAccountNumber(),
                    TransactionType.INTEREST_CREDIT,
                    monthlyInterest,
                    newBalance,
                    LocalDateTime.now(),
                    "Monthly interest credit (" + account.getAccountType().getDisplayName() + ")",
                    ""
            ));
            persist();
        }
        return monthlyInterest;
    }

    public synchronized List<Transaction> getTransactionHistory(String accountNumber, String pin) {
        Account account = requireVerifiedActiveAccount(accountNumber, pin);
        List<Transaction> copy = new ArrayList<>(account.getTransactions());
        Collections.reverse(copy);
        return Collections.unmodifiableList(copy);
    }

    public synchronized void changePin(String accountNumber, String currentPin, String newPin) {
        Account account = requireVerifiedActiveAccount(accountNumber, currentPin);
        SecurityUtil.validatePinFormat(newPin);
        if (currentPin.equals(newPin)) {
            throw new BankingException("New PIN must differ from the current PIN.");
        }
        String newSalt = SecurityUtil.generateSalt();
        String newHash = SecurityUtil.hashPin(newPin, newSalt);
        account.updatePin(newSalt, newHash);
        persist();
    }

    public synchronized BigDecimal closeAccount(String accountNumber, String pin) {
        Account account = requireVerifiedActiveAccount(accountNumber, pin);
        BigDecimal payout = account.getBalance();
        if (payout.compareTo(BigDecimal.ZERO) > 0) {
            account.setBalance(BigDecimal.ZERO);
            account.addTransaction(new Transaction(
                    newTransactionId(),
                    account.getAccountNumber(),
                    TransactionType.WITHDRAWAL,
                    payout,
                    BigDecimal.ZERO,
                    LocalDateTime.now(),
                    "Account closure payout",
                    ""
            ));
        }
        account.setActive(false);
        persist();
        return payout;
    }

    public synchronized List<AccountOverview> listActiveAccountsSummary() {
        List<AccountOverview> list = new ArrayList<>();
        for (Account account : accounts.values()) {
            if (account.isActive()) {
                list.add(toOverview(account));
            }
        }
        return Collections.unmodifiableList(list);
    }

    private Account requireActiveAccount(String accountNumber) {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new AccountNotFoundException("Account number must not be empty.");
        }
        Account account = accounts.get(accountNumber.trim().toUpperCase());
        if (account == null || !account.isActive()) {
            throw new AccountNotFoundException("Active account not found: " + accountNumber.trim());
        }
        return account;
    }

    private Account requireVerifiedActiveAccount(String accountNumber, String pin) {
        Account account = requireActiveAccount(accountNumber);
        if (!SecurityUtil.verifyPin(pin, account.getPinSalt(), account.getPinHash())) {
            throw new AuthenticationException("Invalid PIN for account " + account.getAccountNumber() + ".");
        }
        return account;
    }

    private BigDecimal requirePositiveAmount(BigDecimal amount) {
        BigDecimal normalized = MoneyUtil.normalize(amount);
        if (normalized.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero.");
        }
        return normalized;
    }

    private void ensureSufficientBalanceAfterDebit(Account account, BigDecimal debitAmount) {
        BigDecimal remaining = account.getBalance().subtract(debitAmount);
        BigDecimal minimum = account.getAccountType().getMinimumBalance();
        if (remaining.compareTo(BigDecimal.ZERO) < 0) {
            throw new InsufficientFundsException(
                    "Insufficient funds. Available balance: " + MoneyUtil.format(account.getBalance())
            );
        }
        if (remaining.compareTo(minimum) < 0) {
            throw new InsufficientFundsException(
                    account.getAccountType().getDisplayName()
                            + " accounts must maintain a minimum balance of "
                            + MoneyUtil.format(minimum)
                            + ". Available to withdraw: "
                            + MoneyUtil.format(account.getBalance().subtract(minimum))
            );
        }
    }

    private String generateAccountNumber() {
        String candidate;
        do {
            candidate = "ACC" + nextAccountSequence++;
        } while (accounts.containsKey(candidate));
        return candidate;
    }

    private String newTransactionId() {
        return "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private String normalizeNote(String note, String fallback) {
        return (note == null || note.isBlank()) ? fallback : note.trim();
    }

    private void persist() {
        repository.save(new BankRepository.BankSnapshot(nextAccountSequence, accounts));
    }

    private AccountOverview toOverview(Account account) {
        return new AccountOverview(
                account.getAccountNumber(),
                account.getHolderName(),
                account.getAccountType(),
                account.getBalance(),
                account.isActive(),
                account.getCreatedAt()
        );
    }
}
