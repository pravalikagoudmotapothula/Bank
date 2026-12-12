package com.bank.cli;

import com.bank.exception.BankingException;
import com.bank.model.AccountType;
import com.bank.model.Transaction;
import com.bank.service.BankService;
import com.bank.util.MoneyUtil;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Scanner;

/**
 * Interactive console UI for the Pure Java Banking System.
 */
public class BankConsoleApp {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final BankService bankService;
    private final Scanner scanner;

    public BankConsoleApp(BankService bankService, Scanner scanner) {
        this.bankService = bankService;
        this.scanner = scanner;
    }

    public void run() {
        printBanner();
        boolean running = true;
        while (running) {
            printMenu();
            String choice = prompt("Select an option");
            if (choice == null) {
                break;
            }
            try {
                switch (choice.trim()) {
                    case "1" -> handleCreateAccount();
                    case "2" -> handleDeposit();
                    case "3" -> handleWithdraw();
                    case "4" -> handleTransfer();
                    case "5" -> handleCheckBalance();
                    case "6" -> handleTransactionHistory();
                    case "7" -> handleApplyInterest();
                    case "8" -> handleChangePin();
                    case "9" -> handleCloseAccount();
                    case "10" -> handleListAccounts();
                    case "0" -> {
                        System.out.println("\nThank you for banking with us. Goodbye!");
                        running = false;
                    }
                    default -> System.out.println("Invalid selection. Please enter a number from 0 to 10.");
                }
            } catch (BankingException ex) {
                System.out.println("Error: " + ex.getMessage());
            } catch (Exception ex) {
                System.out.println("Unexpected error: " + ex.getMessage());
            }
        }
    }

    private void printBanner() {
        System.out.println("==========================================");
        System.out.println("      PURE JAVA BANKING SYSTEM (CLI)      ");
        System.out.println("==========================================");
    }

    private void printMenu() {
        System.out.println();
        System.out.println("--------------- MAIN MENU ----------------");
        System.out.println(" 1. Open New Account");
        System.out.println(" 2. Deposit Funds");
        System.out.println(" 3. Withdraw Funds");
        System.out.println(" 4. Transfer Funds");
        System.out.println(" 5. Check Account Balance & Details");
        System.out.println(" 6. View Transaction Statement");
        System.out.println(" 7. Apply Monthly Interest");
        System.out.println(" 8. Change PIN");
        System.out.println(" 9. Close Account");
        System.out.println("10. List Active Accounts");
        System.out.println(" 0. Exit");
        System.out.println("------------------------------------------");
    }

    private void handleCreateAccount() {
        String holderName = promptRequired("Account Holder Name");
        AccountType accountType = promptAccountType();
        String pin = promptRequired("Create 4-6 digit PIN");
        BigDecimal initialDeposit = MoneyUtil.parseNonNegative(
                promptRequired("Initial Deposit (" + accountType.getDisplayName()
                        + " min " + MoneyUtil.format(accountType.getMinimumBalance()) + ")")
        );

        BankService.AccountOverview created = bankService.createAccount(holderName, pin, accountType, initialDeposit);
        System.out.println("\nAccount created successfully!");
        printAccountOverview(created);
    }

    private void handleDeposit() {
        String accountNumber = promptRequired("Account Number");
        BigDecimal amount = MoneyUtil.parsePositive(promptRequired("Deposit Amount"));
        String note = prompt("Note (optional)");

        BankService.AccountOverview updated = bankService.deposit(accountNumber, amount, note);
        System.out.println("\nDeposit successful! Updated balance: " + MoneyUtil.format(updated.balance()));
    }

    private void handleWithdraw() {
        String accountNumber = promptRequired("Account Number");
        String pin = promptRequired("PIN");
        BigDecimal amount = MoneyUtil.parsePositive(promptRequired("Withdrawal Amount"));
        String note = prompt("Note (optional)");

        BankService.AccountOverview updated = bankService.withdraw(accountNumber, pin, amount, note);
        System.out.println("\nWithdrawal successful! Updated balance: " + MoneyUtil.format(updated.balance()));
    }

    private void handleTransfer() {
        String fromAccount = promptRequired("Source Account Number");
        String pin = promptRequired("Source Account PIN");
        String toAccount = promptRequired("Destination Account Number");
        BigDecimal amount = MoneyUtil.parsePositive(promptRequired("Transfer Amount"));
        String note = prompt("Transfer Reference (optional)");

        BankService.AccountOverview updated = bankService.transfer(fromAccount, pin, toAccount, amount, note);
        System.out.println("\nTransfer completed! Source balance: " + MoneyUtil.format(updated.balance()));
    }

    private void handleCheckBalance() {
        String accountNumber = promptRequired("Account Number");
        String pin = promptRequired("PIN");

        BankService.AccountOverview overview = bankService.authenticate(accountNumber, pin);
        System.out.println();
        printAccountOverview(overview);
    }

    private void handleTransactionHistory() {
        String accountNumber = promptRequired("Account Number");
        String pin = promptRequired("PIN");

        List<Transaction> transactions = bankService.getTransactionHistory(accountNumber, pin);
        if (transactions.isEmpty()) {
            System.out.println("\nNo transactions found for account " + accountNumber.trim().toUpperCase() + ".");
            return;
        }

        System.out.println("\nTransaction Statement (most recent first):");
        System.out.printf("%-13s %-19s %-16s %12s %12s  %s%n",
                "TXN ID", "TIMESTAMP", "TYPE", "AMOUNT", "BALANCE", "DESCRIPTION");
        System.out.println("-----------------------------------------------------------------------------------------------");
        for (Transaction txn : transactions) {
            System.out.printf("%-13s %-19s %-16s %12s %12s  %s%n",
                    txn.id(),
                    DATE_FORMAT.format(txn.timestamp()),
                    txn.type().getLabel(),
                    MoneyUtil.format(txn.amount()),
                    MoneyUtil.format(txn.balanceAfter()),
                    txn.description()
            );
        }
    }

    private void handleApplyInterest() {
        String accountNumber = promptRequired("Account Number");
        String pin = promptRequired("PIN");

        BigDecimal credited = bankService.applyMonthlyInterest(accountNumber, pin);
        if (credited.compareTo(BigDecimal.ZERO) > 0) {
            System.out.println("\nMonthly interest credited: " + MoneyUtil.format(credited));
        } else {
            System.out.println("\nNo interest accrued for the current balance.");
        }
    }

    private void handleChangePin() {
        String accountNumber = promptRequired("Account Number");
        String currentPin = promptRequired("Current PIN");
        String newPin = promptRequired("New 4-6 digit PIN");

        bankService.changePin(accountNumber, currentPin, newPin);
        System.out.println("\nPIN updated successfully.");
    }

    private void handleCloseAccount() {
        String accountNumber = promptRequired("Account Number");
        String pin = promptRequired("PIN");
        String confirm = promptRequired("Confirm account closure? (yes/no)");
        if (!"yes".equalsIgnoreCase(confirm.trim())) {
            System.out.println("Account closure cancelled.");
            return;
        }

        BigDecimal payout = bankService.closeAccount(accountNumber, pin);
        System.out.println("\nAccount " + accountNumber.trim().toUpperCase()
                + " closed. Final payout disbursed: " + MoneyUtil.format(payout));
    }

    private void handleListAccounts() {
        List<BankService.AccountOverview> active = bankService.listActiveAccountsSummary();
        if (active.isEmpty()) {
            System.out.println("\nNo active accounts registered yet.");
            return;
        }
        System.out.println("\nActive Accounts:");
        System.out.printf("%-12s %-24s %-10s %-19s%n", "ACCOUNT #", "HOLDER NAME", "TYPE", "CREATED AT");
        System.out.println("---------------------------------------------------------------------");
        for (BankService.AccountOverview item : active) {
            System.out.printf("%-12s %-24s %-10s %-19s%n",
                    item.accountNumber(),
                    item.holderName(),
                    item.accountType().getDisplayName(),
                    DATE_FORMAT.format(item.createdAt())
            );
        }
    }

    private AccountType promptAccountType() {
        System.out.println("Account Types: [1] Savings (4% APY, $500 min)  [2] Checking (0.5% APY, $0 min)");
        String input = promptRequired("Choose Account Type (1 or 2)");
        return switch (input.trim()) {
            case "1", "SAVINGS", "savings" -> AccountType.SAVINGS;
            case "2", "CHECKING", "checking" -> AccountType.CHECKING;
            default -> throw new BankingException("Invalid account type selection: " + input);
        };
    }

    private void printAccountOverview(BankService.AccountOverview account) {
        System.out.println("Account Number : " + account.accountNumber());
        System.out.println("Holder Name    : " + account.holderName());
        System.out.println("Account Type   : " + account.accountType().getDisplayName());
        System.out.println("Balance        : " + MoneyUtil.format(account.balance()));
        System.out.println("Status         : " + (account.active() ? "Active" : "Closed"));
        System.out.println("Created At     : " + DATE_FORMAT.format(account.createdAt()));
    }

    private String prompt(String label) {
        System.out.print(label + ": ");
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine();
    }

    private String promptRequired(String label) {
        String value = prompt(label);
        if (value == null || value.isBlank()) {
            throw new BankingException(label + " is required.");
        }
        return value.trim();
    }
}
