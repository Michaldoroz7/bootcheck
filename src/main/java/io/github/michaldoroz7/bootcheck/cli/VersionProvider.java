package io.github.michaldoroz7.bootcheck.cli;

import picocli.CommandLine;

import java.io.InputStream;
import java.util.Properties;

class VersionProvider implements CommandLine.IVersionProvider {
    @Override
    public String[] getVersion() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream("/version.properties")) {
            if (stream == null) {
                throw new IllegalStateException("version.properties missing from classpath");
            }
            Properties props = new Properties();
            props.load(stream);
            return new String[]{"bootcheck " + props.getProperty("version")};
        }
    }
}
