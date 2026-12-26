package com.warehouse.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** What the system did, newest first (shown on the dashboard), also written to the log. */
@Component
public class ActivityLog {

    public record Event(long id, String simTime, String message) {}

    private static final Logger log = LoggerFactory.getLogger(ActivityLog.class);
    private static final int MAX = 200;

    private final Deque<Event> events = new ArrayDeque<>();
    private final AtomicLong ids = new AtomicLong();

    public synchronized void add(String simTime, String message) {
        events.addFirst(new Event(ids.incrementAndGet(), simTime, message));
        while (events.size() > MAX) events.removeLast();
        log.info(message);
    }

    public synchronized List<Event> recent() {
        return new ArrayList<>(events);
    }

    public synchronized void clear() {
        events.clear();
    }
}
