package com.warehouse.dev;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Copies everything written to System.out / System.err (logs and your println's) into the console
 * buffer shown on the UI's Console page, while still printing it to the terminal.
 * Installed once per JVM by WarehouseApplication.main. Part of the dev tooling - DO NOT EDIT.
 */
public final class ConsoleCapture {
    private ConsoleCapture() {}

    public static synchronized void install() {
        if (Boolean.getBoolean("warehouse.dev.consoleInstalled")) return;
        System.setProperty("warehouse.dev.consoleInstalled", "true");
        System.setOut(new PrintStream(new Tee(System.out), true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(new Tee(System.err), true, StandardCharsets.UTF_8));
    }

    private static final class Tee extends OutputStream {
        private final PrintStream original;
        private final ByteArrayOutputStream line = new ByteArrayOutputStream();

        Tee(PrintStream original) {
            this.original = original;
        }

        @Override
        public synchronized void write(int b) {
            original.write(b);
            if (b == '\n') {
                flushLine();
            } else if (b != '\r') {
                line.write(b);
            }
        }

        @Override
        public synchronized void write(byte[] bytes, int off, int len) {
            for (int i = off; i < off + len; i++) write(bytes[i]);
        }

        @Override
        public synchronized void flush() {
            original.flush();
        }

        private void flushLine() {
            String text = line.toString(StandardCharsets.UTF_8);
            line.reset();
            if (!text.isBlank()) DevState.addConsoleLine(text);
        }
    }
}
