package dev.matchbook.engine.journal;

import dev.matchbook.engine.command.Command;

import java.util.List;

public interface CommandJournal {
    void append(Command command);

    List<Command> readAll();
}
