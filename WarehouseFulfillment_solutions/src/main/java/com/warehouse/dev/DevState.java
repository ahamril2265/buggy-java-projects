package com.warehouse.dev;

import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * State that must survive Spring DevTools restarts. A restart throws away every class loaded from
 * target/classes (including static fields), so this keeps its data in JVM-wide system properties,
 * holding only JDK types. Part of the dev tooling - DO NOT EDIT.
 */
public final class DevState {
    private DevState() {}

    private static final String CONSOLE = "warehouse.dev.console";
    private static final String CONSOLE_SEQ = "warehouse.dev.consoleSeq";
    private static final int CONSOLE_MAX = 1000;

    public static String get(String key, String fallback) {
        return System.getProperty("warehouse.dev." + key, fallback);
    }

    public static void set(String key, String value) {
        System.setProperty("warehouse.dev." + key, value == null ? "" : value);
    }

    public static long getLong(String key) {
        try {
            return Long.parseLong(get(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static long increment(String key) {
        long next = getLong(key) + 1;
        set(key, String.valueOf(next));
        return next;
    }

    /** Console lines as "seq\ttext", oldest first. */
    @SuppressWarnings("unchecked")
    public static synchronized ConcurrentLinkedDeque<String> console() {
        Object existing = System.getProperties().get(CONSOLE);
        if (existing instanceof ConcurrentLinkedDeque<?> deque) return (ConcurrentLinkedDeque<String>) deque;
        ConcurrentLinkedDeque<String> created = new ConcurrentLinkedDeque<>();
        System.getProperties().put(CONSOLE, created);
        System.getProperties().put(CONSOLE_SEQ, new AtomicLong());
        return created;
    }

    public static void addConsoleLine(String line) {
        ConcurrentLinkedDeque<String> lines = console();
        AtomicLong seq = (AtomicLong) System.getProperties().get(CONSOLE_SEQ);
        lines.addLast(seq.incrementAndGet() + "\t" + line);
        while (lines.size() > CONSOLE_MAX) lines.pollFirst();
    }

    public static long consoleSeq() {
        console();
        return ((AtomicLong) System.getProperties().get(CONSOLE_SEQ)).get();
    }
}
