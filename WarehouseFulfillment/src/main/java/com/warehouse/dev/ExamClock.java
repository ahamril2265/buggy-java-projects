package com.warehouse.dev;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The exam clock, shared by the grader (src/test) and the web UI.
 *
 *   .exam-start    when the exam started (written by the first test run or "Start exam clock" in the UI)
 *   .exam-history  one line per score run: "<instant> <score>"
 *
 * DO NOT EDIT.
 */
public final class ExamClock {
    public static final Duration LIMIT = Duration.ofMinutes(60);
    public static final int MAX_SCORE = 100;

    private static final Path START = Path.of(".exam-start");
    private static final Path HISTORY = Path.of(".exam-history");

    public record Run(Instant at, int score) {}

    private ExamClock() {}

    public static Optional<Instant> start() {
        if (!Files.exists(START)) return Optional.empty();
        try {
            return Optional.of(Instant.parse(Files.readString(START).trim()));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /** The exam start, starting the clock now if it is not running yet. */
    public static Instant startIfNeeded() {
        return start().orElseGet(ExamClock::reset);
    }

    /** Start the clock again from zero and forget the previous runs. */
    public static Instant reset() {
        Instant now = Instant.now();
        try {
            Files.writeString(START, now.toString());
            Files.deleteIfExists(HISTORY);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return now;
    }

    public static void recordRun(int score) {
        try {
            Files.writeString(HISTORY, Instant.now() + " " + score + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static List<Run> runs() {
        List<Run> runs = new ArrayList<>();
        if (!Files.exists(HISTORY)) return runs;
        try {
            for (String line : Files.readAllLines(HISTORY)) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length == 2) runs.add(new Run(Instant.parse(parts[0]), Integer.parseInt(parts[1])));
            }
        } catch (IOException | RuntimeException e) {
            // a damaged history file only costs the history
        }
        return runs;
    }

    /** The first run that reached the full score, if any. */
    public static Optional<Run> finish() {
        return runs().stream().filter(r -> r.score() >= MAX_SCORE).findFirst();
    }

    /** The best score reached before the time limit ran out. */
    public static Optional<Integer> scoreAtDeadline(Instant start) {
        Instant deadline = start.plus(LIMIT);
        return runs().stream().filter(r -> !r.at().isAfter(deadline)).map(Run::score).max(Integer::compare);
    }

    public static String mmss(Duration duration) {
        long seconds = Math.abs(duration.getSeconds());
        String text = String.format("%02d:%02d", seconds / 60, seconds % 60);
        return duration.isNegative() ? "-" + text : text;
    }

    /** "23:41 used, 36:19 left" or "TIME'S UP - 05:12 over". */
    public static String status(Instant start, Instant now) {
        Duration used = Duration.between(start, now);
        Duration left = LIMIT.minus(used);
        if (left.isNegative() || left.isZero()) return "TIME'S UP - " + mmss(left.negated()) + " over the " + mmss(LIMIT) + " limit";
        return mmss(used) + " used, " + mmss(left) + " left";
    }
}
