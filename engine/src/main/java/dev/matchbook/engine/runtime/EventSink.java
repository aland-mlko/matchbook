package dev.matchbook.engine.runtime;

import dev.matchbook.engine.event.EngineEvent;

import java.util.List;

@FunctionalInterface
public interface EventSink {
    void publish(List<EngineEvent> events);
}
