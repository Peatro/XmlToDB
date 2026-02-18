package com.peatroxd.xmltodb.cli;

import com.peatroxd.xmltodb.service.XmlCatalogService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Locale;

@Component
public class CliRunner implements CommandLineRunner {

    private final XmlCatalogService service;

    public CliRunner(XmlCatalogService service) {
        this.service = service;
    }

    @Override
    public void run(String... args) {
        if (args.length > 0) {
            runOnce(args);
            return;
        }
        runInteractive();
    }

    private void runInteractive() {
        printHelp();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(System.in))) {
            while (true) {
                System.out.print("xmltodb> ");
                String line = reader.readLine();
                if (line == null) break;
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] tokens = line.split("\\s+");
                String cmd = tokens[0].toLowerCase(Locale.ROOT);
                if (isExit(cmd)) break;
                try {
                    handleCommand(tokens);
                } catch (Exception exception) {
                    System.err.println("Error: " + exception.getMessage());
                }
            }
        } catch (IOException ioException) {
            throw new IllegalStateException("Failed to read from stdin", ioException);
        }
    }

    private void runOnce(String[] args) {
        try {
            handleCommand(args);
        } catch (Exception exception) {
            System.err.println("Error: " + exception.getMessage());
            throw exception;
        }
    }

    private void handleCommand(String[] args) {
        if (args.length == 0) {
            printHelp();
            return;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "tables" -> {
                List<String> tables = service.getTableNames();
                System.out.println("Tables: " + tables);
            }
            case "ddl" -> {
                if (args.length < 2) {
                    System.out.println("Usage: ddl <table>");
                    return;
                }
                System.out.println(service.getTableDDL(args[1]));
            }
            case "columns" -> {
                if (args.length < 2) {
                    System.out.println("Usage: columns <table>");
                    return;
                }
                System.out.println("Columns: " + service.getColumnNames(args[1]));
            }
            case "isid" -> {
                if (args.length < 3) {
                    System.out.println("Usage: isid <table> <column>");
                    return;
                }
                boolean isUnique = service.isColumnId(args[1], args[2]);
                System.out.println("Is unique: " + isUnique);
            }
            case "ddl-change" -> {
                if (args.length < 2) {
                    System.out.println("Usage: ddl-change <table>");
                    return;
                }
                String ddlChange = service.getDDLChange(args[1]);
                System.out.println(ddlChange.isBlank() ? "No changes." : ddlChange);
            }
            case "update" -> {
                if (args.length == 1) {
                    service.update();
                } else {
                    service.update(args[1]);
                }
                System.out.println("Update done.");
            }
            case "help" -> printHelp();
            default -> printHelp();
        }
    }

    private void printHelp() {
        System.out.println("""
                Commands:
                  tables                - list available tables from XML
                  ddl <table>           - print CREATE TABLE statement
                  columns <table>       - list columns inferred from XML
                  isid <table> <column> - check if column values are unique
                  ddl-change <table>    - print ALTER TABLE for missing columns
                  update [table]        - upsert data for one table or all
                  help                  - show this help
                  exit | quit           - leave interactive mode
                """);
    }

    private static boolean isExit(String cmd) {
        return "exit".equals(cmd) || "quit".equals(cmd);
    }
}
