package com.peatroxd.xmltodb.cli;

import com.peatroxd.xmltodb.service.XmlCatalogService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CliRunner implements CommandLineRunner {

    private final XmlCatalogService service;

    public CliRunner(XmlCatalogService service) {
        this.service = service;
    }

    @Override
    public void run(String... args) {
        if (args.length == 0) {
            printHelp();
            return;
        }

        switch (args[0]) {
            case "tables" -> {
                List<String> tables = service.getTableNames();
                System.out.println("Tables: " + tables);
            }
            case "ddl" -> {
                if (args.length < 2) throw new IllegalArgumentException("Usage: ddl <table>");
                System.out.println(service.getTableDDL(args[1]));
            }
            case "update" -> {
                if (args.length == 1) {
                    service.update();
                } else {
                    service.update(args[1]);
                }
                System.out.println("Update done.");
            }
            default -> printHelp();
        }
    }

    private void printHelp() {
        System.out.println("""
                Commands:
                  tables
                  ddl <table>
                  update [table]
                """);
    }
}
