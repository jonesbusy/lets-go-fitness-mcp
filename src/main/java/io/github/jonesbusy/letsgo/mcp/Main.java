package io.github.jonesbusy.letsgo.mcp;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.annotations.QuarkusMain;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * MCP messages are UTF-8 JSON. The JVM encodes stdout with the locale charset, which turns accents into '?' under a
 * POSIX locale (LANG=C, containers, some MCP clients). Replace stdout before the stdio extension captures it.
 */
@QuarkusMain
public class Main {

    public static void main(String[] args) {
        System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
        Quarkus.run(args);
    }
}
