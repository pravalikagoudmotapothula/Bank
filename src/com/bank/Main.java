package com.bank;

import com.bank.cli.BankConsoleApp;
import com.bank.repository.FileBankRepository;
import com.bank.service.BankService;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Scanner;

/**
 * Application entry point for the Pure Java Banking System.
 */
public class Main {
    private static final String DEFAULT_DATA_FILE = "data/bank.db";

    public static void main(String[] args) {
        Path dataPath = resolveDataPath(args);
        FileBankRepository repository = new FileBankRepository(dataPath);
        BankService bankService = new BankService(repository);

        try (Scanner scanner = new Scanner(System.in)) {
            BankConsoleApp app = new BankConsoleApp(bankService, scanner);
            app.run();
        }
    }

    private static Path resolveDataPath(String[] args) {
        for (int i = 0; i < args.length - 1; i++) {
            if ("--data".equals(args[i])) {
                return Paths.get(args[i + 1]);
            }
        }
        return Paths.get(DEFAULT_DATA_FILE);
    }
}
