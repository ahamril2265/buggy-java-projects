package com.warehouse;

import com.warehouse.dev.ConsoleCapture;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;

/**
 * Warehouse Order Fulfillment - Spring Boot application.
 *
 * Run it with start.cmd / start.sh (debugger on port 5005), with `mvnw spring-boot:run`, or press
 * Run / Debug on this class in your IDE. The UI is on http://localhost:8780.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class WarehouseApplication {

    public static void main(String[] args) {
        ConsoleCapture.install();
        chooseFreePort();
        SpringApplication.run(WarehouseApplication.class, args);
    }

    /**
     * Use port 8780 (or -Dwarehouse.port=N), moving up to the next free port if it is taken.
     * Skipped when server.port is set explicitly. Runs again on every DevTools restart.
     */
    private static void chooseFreePort() {
        if (System.getProperty("server.port") != null || System.getenv("SERVER_PORT") != null) return;
        int preferred = Integer.getInteger("warehouse.port", 8780);
        for (int port = preferred; port < preferred + 20; port++) {
            try (ServerSocket socket = new ServerSocket()) {
                socket.setReuseAddress(false);
                socket.bind(new InetSocketAddress("0.0.0.0", port));
                System.setProperty("server.port", String.valueOf(port));
                return;
            } catch (IOException taken) {
                // try the next one
            }
        }
    }
}
