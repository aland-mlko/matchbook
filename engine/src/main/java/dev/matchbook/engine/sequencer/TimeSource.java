package dev.matchbook.engine.sequencer;

@FunctionalInterface
public interface TimeSource {
    long now();
}
