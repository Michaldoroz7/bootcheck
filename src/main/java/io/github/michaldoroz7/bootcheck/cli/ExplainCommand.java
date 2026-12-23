package io.github.michaldoroz7.bootcheck.cli;

import picocli.CommandLine;

@CommandLine.Command(
    name = "explain",
    description = "Explain a specific rule"
)
public class ExplainCommand implements Runnable {
    @Override
    public void run() {
        System.out.println("NOT IMPLEMENTED YET");
    }
}
