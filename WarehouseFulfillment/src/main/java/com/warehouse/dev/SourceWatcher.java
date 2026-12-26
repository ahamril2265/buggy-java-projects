package com.warehouse.dev;

import com.warehouse.model.Order;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Live reload: watches src/main/java and, when you save a file, recompiles it into target/classes.
 * Spring DevTools sees the new classes and restarts the application (same JVM, so an attached
 * debugger stays attached). If the code does not compile, the running version stays up and the
 * compiler error is shown in the UI. Works the same whichever IDE (or editor) you use.
 *
 * Dev profile only. Part of the dev tooling - DO NOT EDIT.
 */
@Component
@Profile("dev")
public class SourceWatcher {

    private static final Logger log = LoggerFactory.getLogger(SourceWatcher.class);

    private final Path sources = Path.of("src", "main", "java").toAbsolutePath();
    private Thread thread;

    @PostConstruct
    void start() {
        Path classes = classesDirectory();
        if (classes == null || !Files.isDirectory(sources)) {
            log.info("Live reload is off (not running from the project's target/classes)");
            return;
        }
        thread = new Thread(() -> {
            recheckFailedBuild();
            watch(classes);
        }, "source-watcher");
        thread.setDaemon(true);
        thread.start();
    }

    /** After a restart: if the last build had failed, check whether the sources compile now. */
    private void recheckFailedBuild() {
        if (Boolean.parseBoolean(DevState.get("build.ok", "true"))) return;
        Path scratch = null;
        try {
            scratch = Files.createTempDirectory("warehouse-recheck");
            String error = runCompiler(scratch);
            DevState.set("build.ok", String.valueOf(error.isEmpty()));
            DevState.set("build.error", error);
        } catch (IOException ignored) {
            // keep the old status
        } finally {
            if (scratch != null) deleteQuietly(scratch);
        }
    }

    private static void deleteQuietly(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // temp files are cleaned up by the OS eventually
        }
    }

    @PreDestroy
    void stop() {
        if (thread != null) thread.interrupt();
    }

    /** Where this app's classes are loaded from, or null when it runs from a jar. */
    static Path classesDirectory() {
        try {
            Path location = Path.of(Order.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isDirectory(location) ? location : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void watch(Path classes) {
        Map<String, Long> last = snapshot();
        try {
            while (!Thread.currentThread().isInterrupted()) {
                Thread.sleep(700);
                Map<String, Long> now = snapshot();
                if (now.equals(last)) continue;
                Thread.sleep(400);                    // let the editor finish saving several files
                Map<String, Long> settled = snapshot();
                List<String> changed = new ArrayList<>();
                TreeSet<String> all = new TreeSet<>(last.keySet());
                all.addAll(settled.keySet());
                for (String file : all) {
                    if (!Objects.equals(last.get(file), settled.get(file))) changed.add(Path.of(file).getFileName().toString());
                }
                last = settled;
                if (!changed.isEmpty()) compile(classes, changed);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void compile(Path classes, List<String> changed) {
        DevState.set("build.building", "true");
        DevState.set("build.changed", String.join(", ", changed));
        log.info("[dev] {} saved - recompiling...", String.join(", ", changed));
        String error = runCompiler(classes);
        DevState.set("build.ok", String.valueOf(error.isEmpty()));
        DevState.set("build.error", error);
        DevState.set("build.at", Instant.now().toString());
        DevState.set("build.building", "false");
        if (!error.isEmpty()) {
            log.warn("[dev] BUILD FAILED - the previous version keeps running.\n{}", error);
            return;
        }
        log.info("[dev] compiled - the app restarts with your change");
        try {
            // spring.devtools.restart.trigger-file: DevTools restarts when this file changes
            Files.writeString(classes.resolve(".reloadtrigger"), Instant.now().toString());
        } catch (IOException e) {
            log.warn("[dev] could not trigger the restart: {}", e.getMessage());
        }
    }

    /** Compile all of src/main/java into `outDir`. Returns "" on success, the compiler output otherwise. */
    private String runCompiler(Path outDir) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) return "No Java compiler available: run the app with a JDK, not a JRE.";
        List<String> args = new ArrayList<>(List.of("--release", "17", "-encoding", "UTF-8", "-g", "-parameters", "-nowarn",
                "-proc:none", "-cp", System.getProperty("java.class.path"), "-d", outDir.toString()));
        args.addAll(javaFiles());
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream stream = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        int code = compiler.run(null, stream, stream, args.toArray(String[]::new));
        if (code == 0) return "";
        String output = buffer.toString(StandardCharsets.UTF_8);
        return output.isBlank() ? "javac failed with exit code " + code : output;
    }

    private List<String> javaFiles() {
        try (Stream<Path> walk = Files.walk(sources)) {
            return walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private Map<String, Long> snapshot() {
        Map<String, Long> files = new HashMap<>();
        for (String file : javaFiles()) {
            try {
                Path p = Path.of(file);
                files.put(file, Files.getLastModifiedTime(p).toMillis() * 31 + Files.size(p));
            } catch (IOException ignored) {
                // removed while scanning
            }
        }
        return files;
    }
}
