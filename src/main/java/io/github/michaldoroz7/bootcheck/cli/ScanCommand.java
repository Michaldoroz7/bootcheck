package io.github.michaldoroz7.bootcheck.cli;

import picocli.CommandLine.Command;

@Command(
    name = "scan",
    description = "Scan the application for potential issues"
)
public class ScanCommand implements Runnable {
    @Override
    public void run() {
        System.out.println("Scanning application for potential issues...");
        System.out.println("NOT IMPLEMENTED YET");
    }
}
