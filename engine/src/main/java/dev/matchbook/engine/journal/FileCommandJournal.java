package dev.matchbook.engine.journal;

import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.instrument.InstrumentRegistry;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

public final class FileCommandJournal implements CommandJournal, AutoCloseable {
    private final Path path;
    private final CommandCodec codec;
    private final BufferedWriter writer;

    public FileCommandJournal(Path path, InstrumentRegistry registry) {
        this.path = path;
        this.codec = new CommandCodec(registry);
        try {
            this.writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot open journal " + path, e);
        }
    }

    @Override
    public synchronized void append(Command command) {
        try {
            writer.write(codec.encode(command));
            writer.newLine();
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot append to journal " + path, e);
        }
    }

    @Override
    public synchronized List<Command> readAll() {
        try (var lines = Files.lines(path, StandardCharsets.UTF_8)) {
            return lines.filter(line -> !line.isBlank()).map(codec::decode).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read journal " + path, e);
        }
    }

    @Override
    public synchronized void close() {
        try {
            writer.close();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot close journal " + path, e);
        }
    }
}
