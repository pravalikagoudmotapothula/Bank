package com.bank;

import com.bank.exception.AccountNotFoundException;
import com.bank.exception.AuthenticationException;
import com.bank.exception.BankingException;
import com.bank.exception.InsufficientFundsException;
import com.bank.exception.InvalidAmountException;
import com.bank.model.AccountType;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.repository.FileBankRepository;
import com.bank.service.BankService;
import com.bank.util.MoneyUtil;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Self-contained pure Java test suite (zero external test framework dependencies).
 */
public class BankServiceTest {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws IOException {
        Path tempDir = Files.createTempDirectory("bank-test-");
        try {
            runTest("Account creation and PIN authentication", () -> testAccountCreationAndAuth(tempDir));
            runTest("Deposit and withdrawal rules", () -> testDepositAndWithdrawal(tempDir));
            runTest("Atomic funds transfer and rollback", () -> testTransferAndRollback(tempDir));
            runTest("Savings monthly interest credit", () -> testMonthlyInterest(tempDir));
            runTest("PIN change and validation", () -> testChangePin(tempDir));
            runTest("Account closure payout and deactivation", () -> testAccountClosure(tempDir));
            runTest("File persistence round-trip", () -> testPersistenceRoundTrip(tempDir));
            runTest("Money utility parsing", BankServiceTest::testMoneyParsing);
        } finally {
            deleteRecursively(tempDir);
        }

        System.out.println();
        System.out.println("Test Summary: " + passed + " passed, " + failed + " failed.");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testAccountCreationAndAuth(Path tempDir) {
        BankService service = newService(tempDir, "auth.db");
        BankService.AccountOverview savings = service.createAccount(
                "Alice Johnson", "1234", AccountType.SAVINGS, new BigDecimal("1000.00"));
        assertEqual("ACC100001", savings.accountNumber(), "First account number");
        assertEqual(new BigDecimal("1000.00"), savings.balance(), "Opening balance");

        BankService.AccountOverview authed = service.authenticate("acc100001", "1234");
        assertEqual("Alice Johnson", authed.holderName(), "Case-insensitive account lookup");

        assertThrows(AuthenticationException.class, () -> service.authenticate("ACC100001", "9999"), "Wrong PIN");
        assertThrows(InvalidAmountException.class,
                () -> service.createAccount("Bob", "4321", AccountType.SAVINGS, new BigDecimal("100.00")),
                "Savings below minimum balance");
        assertThrows(BankingException.class,
                () -> service.createAccount("Bob", "12", AccountType.CHECKING, BigDecimal.ZERO),
                "Short PIN rejected");
    }

    private static void testDepositAndWithdrawal(Path tempDir) {
        BankService service = newService(tempDir, "dep-wd.db");
        BankService.AccountOverview checking = service.createAccount(
                "Bob Smith", "2468", AccountType.CHECKING, new BigDecimal("100.00"));

        BankService.AccountOverview afterDep = service.deposit(checking.accountNumber(), new BigDecimal("50.25"), "Paycheck");
        assertEqual(new BigDecimal("150.25"), afterDep.balance(), "Balance after deposit");

        BankService.AccountOverview afterWd = service.withdraw(checking.accountNumber(), "2468", new BigDecimal("50.25"), "ATM");
        assertEqual(new BigDecimal("100.00"), afterWd.balance(), "Balance after withdrawal");

        assertThrows(InsufficientFundsException.class,
                () -> service.withdraw(checking.accountNumber(), "2468", new BigDecimal("200.00"), "Overdraw"),
                "Overdraft rejected");

        BankService.AccountOverview savings = service.createAccount(
                "Cara Lee", "1357", AccountType.SAVINGS, new BigDecimal("600.00"));
        assertThrows(InsufficientFundsException.class,
                () -> service.withdraw(savings.accountNumber(), "1357", new BigDecimal("150.00"), "Below min"),
                "Savings minimum balance enforced");
    }

    private static void testTransferAndRollback(Path tempDir) {
        BankService service = newService(tempDir, "transfer.db");
        BankService.AccountOverview src = service.createAccount(
                "Sender", "1111", AccountType.CHECKING, new BigDecimal("500.00"));
        BankService.AccountOverview dst = service.createAccount(
                "Receiver", "2222", AccountType.CHECKING, new BigDecimal("100.00"));

        service.transfer(src.accountNumber(), "1111", dst.accountNumber(), new BigDecimal("125.50"), "Rent");

        assertEqual(new BigDecimal("374.50"),
                service.authenticate(src.accountNumber(), "1111").balance(), "Source debited");
        assertEqual(new BigDecimal("225.50"),
                service.authenticate(dst.accountNumber(), "2222").balance(), "Destination credited");

        assertThrows(InsufficientFundsException.class,
                () -> service.transfer(src.accountNumber(), "1111", dst.accountNumber(), new BigDecimal("999.00"), "Too big"),
                "Insufficient funds on transfer");
        assertEqual(new BigDecimal("374.50"),
                service.authenticate(src.accountNumber(), "1111").balance(), "Source unchanged after failed transfer");
        assertEqual(new BigDecimal("225.50"),
                service.authenticate(dst.accountNumber(), "2222").balance(), "Target unchanged after failed transfer");

        assertThrows(BankingException.class,
                () -> service.transfer(src.accountNumber(), "1111", src.accountNumber(), new BigDecimal("10.00"), "Self"),
                "Self transfer rejected");
    }

    private static void testMonthlyInterest(Path tempDir) {
        BankService service = newService(tempDir, "interest.db");
        BankService.AccountOverview savings = service.createAccount(
                "Dana", "5555", AccountType.SAVINGS, new BigDecimal("1200.00"));
        // 4% APY on 1200.00 -> 4.00 per month
        BigDecimal interest = service.applyMonthlyInterest(savings.accountNumber(), "5555");
        assertEqual(new BigDecimal("4.00"), interest, "Monthly interest calculation");
        assertEqual(new BigDecimal("1204.00"),
                service.authenticate(savings.accountNumber(), "5555").balance(), "Balance includes interest");
    }

    private static void testChangePin(Path tempDir) {
        BankService service = newService(tempDir, "pin.db");
        BankService.AccountOverview acc = service.createAccount(
                "Evan", "1234", AccountType.CHECKING, new BigDecimal("50.00"));

        service.changePin(acc.accountNumber(), "1234", "9876");
        assertThrows(AuthenticationException.class,
                () -> service.authenticate(acc.accountNumber(), "1234"), "Old PIN invalid");
        assertEqual("Evan", service.authenticate(acc.accountNumber(), "9876").holderName(), "New PIN valid");
    }

    private static void testAccountClosure(Path tempDir) {
        BankService service = newService(tempDir, "close.db");
        BankService.AccountOverview savings = service.createAccount(
                "Fay", "7777", AccountType.SAVINGS, new BigDecimal("650.00"));

        BigDecimal payout = service.closeAccount(savings.accountNumber(), "7777");
        assertEqual(new BigDecimal("650.00"), payout, "Closure disburses remaining balance");

        assertThrows(AccountNotFoundException.class,
                () -> service.authenticate(savings.accountNumber(), "7777"), "Closed account inaccessible");
        assertThrows(AccountNotFoundException.class,
                () -> service.deposit(savings.accountNumber(), new BigDecimal("10.00"), "Late deposit"),
                "Deposit to closed account rejected");
    }

    private static void testPersistenceRoundTrip(Path tempDir) {
        Path dbFile = tempDir.resolve("persist.db");
        BankService firstInstance = new BankService(new FileBankRepository(dbFile));
        BankService.AccountOverview acc = firstInstance.createAccount(
                "Grace | Hopper", "4321", AccountType.CHECKING, new BigDecimal("250.00"));
        firstInstance.deposit(acc.accountNumber(), new BigDecimal("75.00"), "Bonus | Q4");

        // Reload in a brand new BankService instance
        BankService reloaded = new BankService(new FileBankRepository(dbFile));
        BankService.AccountOverview loadedAcc = reloaded.authenticate(acc.accountNumber(), "4321");
        assertEqual("Grace | Hopper", loadedAcc.holderName(), "Special characters preserved");
        assertEqual(new BigDecimal("325.00"), loadedAcc.balance(), "Persisted balance");

        List<Transaction> history = reloaded.getTransactionHistory(acc.accountNumber(), "4321");
        assertEqual(2, history.size(), "Persisted transaction count");
        assertEqual(TransactionType.DEPOSIT, history.get(0).type(), "Most recent transaction first");
        assertEqual("Bonus | Q4", history.get(0).description(), "Description preserved");

        BankService.AccountOverview next = reloaded.createAccount(
                "Alan", "9999", AccountType.CHECKING, BigDecimal.ZERO);
        assertEqual("ACC100002", next.accountNumber(), "Account sequence persisted");
    }

    private static void testMoneyParsing() {
        assertEqual(new BigDecimal("12.30"), MoneyUtil.parsePositive("12.3"), "Scale normalized to 2");
        assertEqual("$1,250.50", MoneyUtil.format(new BigDecimal("1250.50")), "USD formatting");
        assertThrows(InvalidAmountException.class, () -> MoneyUtil.parsePositive("0"), "Zero rejected for positive");
        assertThrows(InvalidAmountException.class, () -> MoneyUtil.parsePositive("1.234"), "3 decimals rejected");
    }

    private static BankService newService(Path tempDir, String filename) {
        return new BankService(new FileBankRepository(tempDir.resolve(filename)));
    }

    private static void runTest(String name, Runnable testBody) {
        try {
            testBody.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable ex) {
            failed++;
            System.out.println("[FAIL] " + name + " -> " + ex.getMessage());
            ex.printStackTrace(System.out);
        }
    }

    private static void assertEqual(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " (expected: " + expected + ", actual: " + actual + ")");
        }
    }

    private static void assertThrows(Class<? extends Throwable> expectedType, Runnable action, String message) {
        try {
            action.run();
        } catch (Throwable ex) {
            if (expectedType.isInstance(ex)) {
                return;
            }
            throw new AssertionError(message + " (expected " + expectedType.getSimpleName()
                    + ", got " + ex.getClass().getSimpleName() + ": " + ex.getMessage() + ")");
        }
        throw new AssertionError(message + " (expected " + expectedType.getSimpleName() + ", but nothing was thrown)");
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        }
    }
}
