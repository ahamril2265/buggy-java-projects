package com.warehouse.dev;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;

/**
 * When the app is ready: count (re)starts, print where everything is, and open the browser the
 * first time. Dev profile only. Part of the dev tooling - DO NOT EDIT.
 */
@Component
@Profile("dev")
public class DevStartup {

    private static final Logger log = LoggerFactory.getLogger(DevStartup.class);

    private final Environment environment;

    public DevStartup(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ready() {
        long starts = DevState.increment("restarts");
        DevState.set("startedAt", Instant.now().toString());
        String port = environment.getProperty("local.server.port", environment.getProperty("server.port", "8780"));
        String url = "http://localhost:" + port;
        if (starts > 1) {
            log.info("[dev] app restarted with your latest code - the demo data was reset");
            return;
        }
        String preferred = System.getProperty("warehouse.port", "8780");
        System.out.println();
        System.out.println("  Warehouse Fulfillment - Spring Boot - debug environment");
        System.out.println("  ----------------------------------------------------------------");
        System.out.println("  UI         " + url + (port.equals(preferred) ? "" : "   (port " + preferred + " was taken)"));
        System.out.println("  REST API   " + url + "/api");
        System.out.println("  Debugger   localhost:5005 (when started with start.cmd)  - see docs/DEV_ENVIRONMENT.md");
        System.out.println("  Live code  save a file in src/main/java -> recompile -> restart");
        System.out.println("  Stop       close this window or press Ctrl+C");
        System.out.println();
        if (!Boolean.getBoolean("warehouse.noBrowser")) openBrowser(url);
    }

    private static void openBrowser(String url) {
        String os = System.getProperty("os.name").toLowerCase();
        try {
            if (os.contains("win")) new ProcessBuilder("cmd", "/c", "start", "", url).start();
            else if (os.contains("mac")) new ProcessBuilder("open", url).start();
            else new ProcessBuilder("xdg-open", url).start();
        } catch (IOException e) {
            log.info("Open {} in your browser", url);
        }
    }
}
