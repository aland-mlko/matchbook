package dev.matchbook.engine.journal;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.OrderType;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.TimeInForce;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static dev.matchbook.engine.TestInstruments.REGISTRY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommandCodecTest {
    private static final Instrument XYZ = REGISTRY.get("XYZ-USD");

    private final CommandCodec codec = new CommandCodec(REGISTRY);

    @Test
    void a_place_order_survives_a_round_trip() {
        Command place = new PlaceOrder(7, new Order(42, 3, XYZ, Side.SELL, OrderType.LIMIT, TimeInForce.IOC,
                105, 9, 1_700_000_000_000L));

        assertThat(codec.decode(codec.encode(place))).isEqualTo(place);
    }

    @Test
    void a_cancel_order_survives_a_round_trip() {
        Command cancel = new CancelOrder(8, 1_700_000_000_001L, XYZ, 42, 3);

        assertThat(codec.decode(codec.encode(cancel))).isEqualTo(cancel);
    }

    @Test
    void decoding_resolves_the_shared_instrument_instance() {
        PlaceOrder decoded = (PlaceOrder) codec.decode(codec.encode(
                new PlaceOrder(1, Order.market(1, 1, XYZ, Side.BUY, 5, 0))));

        assertThat(decoded.order().instrument()).isSameAs(XYZ);
    }

    @Test
    void the_line_format_is_plain_and_readable() {
        assertThat(codec.encode(new CancelOrder(8, 99, XYZ, 42, 3))).isEqualTo("C|8|99|XYZ-USD|42|3");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "X|1", "C|1|2|XYZ-USD|4", "C|1|2|NOPE-USD|4|5", "P|1|2|XYZ-USD|4|5|UP|LIMIT|GTC|100|1"})
    void corrupt_lines_are_reported(String line) {
        assertThatThrownBy(() -> codec.decode(line)).isInstanceOf(CorruptJournalException.class);
    }
}
