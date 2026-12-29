package dev.matchbook.engine.runtime;

import dev.matchbook.engine.event.EngineEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryEventLog implements EventSink {
    private final Map<String, List<EngineEvent>> bySymbol = new ConcurrentHashMap<>();

    @Override
    public void publish(List<EngineEvent> events) {
        for (EngineEvent event : events) {
            List<EngineEvent> log = bySymbol.computeIfAbsent(event.meta().symbol(), symbol -> new ArrayList<>());
            synchronized (log) {
                log.add(event);
            }
        }
    }

    public List<EngineEvent> events(String symbol) {
        List<EngineEvent> log = bySymbol.get(symbol);
        if (log == null) return List.of();
        synchronized (log) {
            return List.copyOf(log);
        }
    }
}
