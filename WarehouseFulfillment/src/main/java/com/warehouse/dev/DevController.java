package com.warehouse.dev;

import com.warehouse.config.CurrentWorld;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The dev endpoints behind the UI's header, Tests and Console pages: app/build status, restart,
 * console, test runs and the exam clock. Dev profile only. Part of the dev tooling - DO NOT EDIT.
 */
@RestController
@RequestMapping("/dev")
@Profile("dev")
public class DevController {

    private static final Logger log = LoggerFactory.getLogger(DevController.class);

    private final TestRunner tests;
    private final CurrentWorld world;

    public DevController(TestRunner tests, CurrentWorld world) {
        this.tests = tests;
        this.world = world;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> backend = new LinkedHashMap<>();
        backend.put("state", "running");
        backend.put("info", "");
        Instant started = Instant.parse(DevState.get("startedAt", Instant.now().toString()));
        backend.put("upSeconds", Duration.between(started, Instant.now()).getSeconds());
        backend.put("restarts", Math.max(0, DevState.getLong("restarts") - 1));
        backend.put("debugPort", debugPort());
        backend.put("pid", ProcessHandle.current().pid());
        backend.put("liveReload", SourceWatcher.classesDirectory() != null);

        Map<String, Object> build = new LinkedHashMap<>();
        build.put("building", Boolean.parseBoolean(DevState.get("build.building", "false")));
        build.put("ok", Boolean.parseBoolean(DevState.get("build.ok", "true")));
        build.put("error", DevState.get("build.error", ""));
        build.put("at", DevState.get("build.at", null));
        String changed = DevState.get("build.changed", "");
        build.put("changed", changed.isBlank() ? List.of() : List.of(changed.split(", ")));
        build.put("testsRunning", tests.isRunning());

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("backend", backend);
        status.put("build", build);
        return status;
    }

    /** The JDWP port from this JVM's arguments, or null when no debugger agent is loaded. */
    private static Integer debugPort() {
        for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
            if (arg.contains("jdwp") && arg.contains("address=")) {
                String address = arg.substring(arg.indexOf("address=") + 8).split(",")[0];
                try {
                    return Integer.parseInt(address.substring(address.lastIndexOf(':') + 1));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null;
    }

    /** Restart the whole application (Spring DevTools), or just reset the data if DevTools is not active. */
    @PostMapping("/restart")
    public ResponseEntity<Map<String, Object>> restart() {
        try {
            Class<?> restarter = Class.forName("org.springframework.boot.devtools.restart.Restarter");
            Object instance = restarter.getMethod("getInstance").invoke(null);
            log.info("[dev] restart requested from the UI");
            new Thread(() -> {
                try {
                    Thread.sleep(200);
                    restarter.getMethod("restart").invoke(instance);
                } catch (Exception e) {
                    log.warn("[dev] restart failed: {}", e.toString());
                }
            }, "ui-restart").start();
            return ResponseEntity.accepted().body(Map.of("ok", true, "mode", "restart"));
        } catch (Exception notAvailable) {
            world.reset();
            return ResponseEntity.ok(Map.of("ok", true, "mode", "reset",
                    "message", "DevTools is not active, so only the data was reset. Restart the app to load code changes."));
        }
    }

    @GetMapping("/console")
    public Map<String, Object> console(@RequestParam(name = "after", defaultValue = "0") long after) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (String entry : DevState.console()) {
            int tab = entry.indexOf('\t');
            long seq = Long.parseLong(entry.substring(0, tab));
            if (seq > after) lines.add(Map.of("seq", seq, "text", entry.substring(tab + 1)));
        }
        return Map.of("lines", lines, "last", DevState.consoleSeq());
    }

    @PostMapping("/tests/run")
    public ResponseEntity<Map<String, Object>> runTests() {
        Map<String, Object> result = tests.run();
        if (Boolean.TRUE.equals(result.get("busy"))) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "busy", "message", "A test run is already in progress"));
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/exam")
    public Map<String, Object> exam() {
        Optional<Instant> start = ExamClock.start();
        List<Map<String, Object>> runs = new ArrayList<>();
        Integer latest = null;
        for (ExamClock.Run run : ExamClock.runs()) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("atSeconds", start.map(s -> Duration.between(s, run.at()).getSeconds()).orElse(null));
            r.put("score", run.score());
            runs.add(r);
            latest = run.score();
        }
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("started", start.isPresent());
        json.put("limitSeconds", ExamClock.LIMIT.getSeconds());
        json.put("usedSeconds", start.map(s -> Duration.between(s, Instant.now()).getSeconds()).orElse(0L));
        json.put("latestScore", latest);
        json.put("maxScore", ExamClock.MAX_SCORE);
        json.put("runs", runs);
        start.ifPresent(s -> {
            ExamClock.finish().ifPresent(f -> json.put("finishedSeconds", Duration.between(s, f.at()).getSeconds()));
            ExamClock.scoreAtDeadline(s).ifPresent(v -> json.put("scoreAtDeadline", v));
        });
        return json;
    }

    @PostMapping("/exam/start")
    public Map<String, Object> startExam() {
        ExamClock.startIfNeeded();
        return exam();
    }

    @PostMapping("/exam/reset")
    public Map<String, Object> resetExam() {
        ExamClock.reset();
        log.info("[dev] exam clock reset - a fresh 60:00 attempt");
        return exam();
    }
}
