package io.github.michaldoroz7.bootcheck.cli;

import picocli.CommandLine;

@CommandLine.Command(name = "bootcheck", mixinStandardHelpOptions = true, versionProvider = VersionProvider.class,
    subcommands = {ScanCommand.class, RulesCommand.class, ExplainCommand.class})
public class BootcheckCommand implements Runnable {
    @Override
    public void run() {

    }

    public static void main(String[] args) {
        int exitCode = new CommandLine(new BootcheckCommand()).execute(args);
        System.exit(exitCode);
    }
}
