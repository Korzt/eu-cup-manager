package com.eucup.stream;

import com.eucup.model.Match;
import com.eucup.model.MatchEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Streams a played match's stored events over SSE, timed from its kick-off.
 *
 * <p>Reading only: the result already exists, so any number of connections, reconnects and
 * pods all show the same match. Event {@code i} is due at
 * {@code kickedOffAt + minute / lastMinute × matchDuration}; a connection gets every event
 * already due at once, then the rest on time. Each SSE event carries its index as its id, so
 * a reconnecting browser (which sends {@code Last-Event-ID}) only gets what it missed.
 *
 * <p>No thread per stream: one small scheduler runs one task per open stream, which sends
 * whatever is due and reschedules itself for the next event. Open streams are capped.
 */
@Slf4j
@Service
public class MatchStreamService implements SmartLifecycle {

    /** How long the browser waits before reconnecting after a dropped stream. */
    static final Duration RECONNECT_DELAY = Duration.ofSeconds(2);

    private final Duration matchDuration;
    private final int maxConcurrentStreams;
    private final Clock clock;
    private final ScheduledExecutorService scheduler;
    private final Set<SseEmitter> open = ConcurrentHashMap.newKeySet();
    private volatile boolean running;

    @Autowired
    public MatchStreamService(@Value("${eucup.stream.match-duration:60s}") Duration matchDuration,
                              @Value("${eucup.stream.max-concurrent:200}") int maxConcurrentStreams,
                              @Value("${eucup.stream.threads:2}") int threads) {
        this(matchDuration, maxConcurrentStreams, threads, Clock.systemUTC());
    }

    MatchStreamService(Duration matchDuration, int maxConcurrentStreams, int threads, Clock clock) {
        this.matchDuration = matchDuration;
        this.maxConcurrentStreams = maxConcurrentStreams;
        this.clock = clock;
        this.scheduler = Executors.newScheduledThreadPool(threads, r -> {
            Thread t = new Thread(r, "match-stream");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Open a stream of {@code events} (in engine order) for a played match.
     *
     * @param lastEventId the {@code Last-Event-ID} the browser sent on reconnect, or -1
     */
    public SseEmitter stream(Match match, List<MatchEvent> events, long lastEventId) {
        if (!running) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Shutting down");
        }
        if (open.size() >= maxConcurrentStreams) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Too many open match streams (max " + maxConcurrentStreams + ")");
        }

        SseEmitter emitter = new SseEmitter(matchDuration.plusSeconds(30).toMillis());
        open.add(emitter);
        emitter.onCompletion(() -> open.remove(emitter));
        emitter.onTimeout(() -> open.remove(emitter));
        emitter.onError(e -> open.remove(emitter));

        Broadcast broadcast = new Broadcast(match, events, emitter, (int) Math.max(-1, lastEventId) + 1);
        scheduler.execute(broadcast);
        return emitter;
    }

    /** When event {@code minute} is due, for a match that kicked off at {@code start}. */
    Instant dueAt(Instant start, int minute, boolean extraTime) {
        int lastMinute = extraTime ? 120 : 90;
        return start.plusMillis((long) ((double) minute / lastMinute * matchDuration.toMillis()));
    }

    int openStreams() {
        return open.size();
    }

    /** One open stream: sends what's due, then reschedules itself for the next event. */
    private final class Broadcast implements Runnable {
        private final Match match;
        private final List<MatchEvent> events;
        private final SseEmitter emitter;
        private final Instant start;
        private int next;
        private boolean first = true;

        Broadcast(Match match, List<MatchEvent> events, SseEmitter emitter, int next) {
            this.match = match;
            this.events = events;
            this.emitter = emitter;
            // Instantly simulated matches have no kick-off: everything is already due
            this.start = match.getKickedOffAt() != null ? match.getKickedOffAt() : Instant.EPOCH;
            this.next = next;
        }

        @Override
        public void run() {
            if (!open.contains(emitter)) return; // client went away or the server is stopping
            try {
                Instant now = clock.instant();
                while (next < events.size()) {
                    MatchEvent event = events.get(next);
                    Instant due = dueAt(start, event.getMinute(), match.isHasExtraTime());
                    if (due.isAfter(now)) {
                        scheduler.schedule(this, Duration.between(now, due).toMillis(), TimeUnit.MILLISECONDS);
                        return;
                    }
                    send(SseEmitter.event().id(String.valueOf(next)).name("match-event").data(toMap(event)));
                    next++;
                }

                // Full-time: not before the broadcast's own end, even if the last event is earlier
                Instant end = dueAt(start, match.isHasExtraTime() ? 120 : 90, match.isHasExtraTime());
                if (end.isAfter(now)) {
                    scheduler.schedule(this, Duration.between(now, end).toMillis(), TimeUnit.MILLISECONDS);
                    return;
                }
                send(SseEmitter.event().id(String.valueOf(events.size())).name("match-end").data(Map.of(
                        "homeScore", match.getHomeScore(),
                        "awayScore", match.getAwayScore(),
                        "hasExtraTime", match.isHasExtraTime(),
                        "hasPenalties", match.isHasPenalties())));
                emitter.complete();
            } catch (IOException | IllegalStateException e) {
                // Client disconnected mid-send; its EventSource will reconnect if it wants more
                open.remove(emitter);
                emitter.completeWithError(e);
            }
        }

        private void send(SseEmitter.SseEventBuilder event) throws IOException {
            if (first) {
                event.reconnectTime(RECONNECT_DELAY.toMillis());
                first = false;
            }
            emitter.send(event);
        }
    }

    private static Map<String, Object> toMap(MatchEvent event) {
        Map<String, Object> map = new HashMap<>();
        map.put("minute", event.getMinute());
        map.put("eventType", event.getEventType().name());
        map.put("description", event.getDescription());
        map.put("playerId", event.getPlayerId());
        map.put("assistPlayerId", event.getAssistPlayerId());
        return map;
    }

    // --- Lifecycle: end streams before the web server's graceful shutdown waits on them ----

    @Override
    public void start() {
        running = true;
    }

    /**
     * Close every open stream. Runs before graceful shutdown (higher phase stops first), so
     * Tomcat isn't left waiting on long-lived SSE requests; browsers reconnect, through the
     * Service, to a pod that is still up and resume from their Last-Event-ID.
     */
    @Override
    public void stop() {
        running = false;
        int closing = open.size();
        open.forEach(SseEmitter::complete);
        open.clear();
        scheduler.shutdownNow();
        if (closing > 0) log.info("Closed {} open match stream(s) for shutdown", closing);
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        return SmartLifecycle.DEFAULT_PHASE;
    }
}
