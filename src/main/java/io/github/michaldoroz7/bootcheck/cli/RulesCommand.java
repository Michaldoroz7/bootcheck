package io.github.michaldoroz7.bootcheck.cli;

import picocli.CommandLine.Command;

@Command(
    name = "rules",
    description = "List all available rules with id and short description"
)
public class RulesCommand implements Runnable {
    @Override
    public void run() {
        System.out.println("BC-H01: Actuator on classpath (ERROR)");
    }
}
