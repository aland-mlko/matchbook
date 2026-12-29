package dev.matchbook.engine.journal;

import dev.matchbook.engine.command.Command;

import java.util.ArrayList;
import java.util.List;

public final class InMemoryCommandJournal implements CommandJournal {
    private final List<Command> commands = new ArrayList<>();

    @Override
    public synchronized void append(Command command) {
        commands.add(command);
    }

    @Override
    public synchronized List<Command> readAll() {
        return List.copyOf(commands);
    }
}
