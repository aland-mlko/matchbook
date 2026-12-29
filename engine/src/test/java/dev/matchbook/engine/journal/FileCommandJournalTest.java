package dev.matchbook.engine.journal;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.Side;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static dev.matchbook.engine.TestInstruments.REGISTRY;
import static org.assertj.core.api.Assertions.assertThat;

class FileCommandJournalTest {
    private static final Instrument XYZ = REGISTRY.get("XYZ-USD");

    @TempDir
    Path dir;

    @Test
    void commands_read_back_in_order_after_reopening() {
        Path file = dir.resolve("commands.log");
        List<Command> written = List.of(
                new PlaceOrder(1, Order.limit(1, 1, XYZ, Side.BUY, 100, 5, 10)),
                new PlaceOrder(2, Order.market(2, 2, XYZ, Side.SELL, 3, 11)),
                new CancelOrder(3, 12, XYZ, 1, 1));

        try (FileCommandJournal journal = new FileCommandJournal(file, REGISTRY)) {
            written.forEach(journal::append);
        }

        try (FileCommandJournal reopened = new FileCommandJournal(file, REGISTRY)) {
            assertThat(reopened.readAll()).containsExactlyElementsOf(written);
            reopened.append(new CancelOrder(4, 13, XYZ, 2, 2));
            assertThat(reopened.readAll()).hasSize(4);
        }
    }

    @Test
    void a_new_journal_is_empty() {
        try (FileCommandJournal journal = new FileCommandJournal(dir.resolve("new.log"), REGISTRY)) {
            assertThat(journal.readAll()).isEmpty();
        }
    }
}
