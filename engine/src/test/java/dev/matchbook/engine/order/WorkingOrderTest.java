package dev.matchbook.engine.order;

import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.instrument.InstrumentRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkingOrderTest {
    private static final Instrument XYZ = InstrumentRegistry.builder()
            .add("XYZ-USD", "XYZ", "USD", 1, 1, 0).build().get("XYZ-USD");

    private final WorkingOrder open = WorkingOrder.open(Order.limit(1, 1, XYZ, Side.BUY, 100, 10, 0));

    @Test
    void fills_return_a_new_value_and_leave_the_old_one_unchanged() {
        WorkingOrder after = open.fill(4);

        assertThat(after.remaining()).isEqualTo(6);
        assertThat(after.filled()).isEqualTo(4);
        assertThat(after.state()).isEqualTo(OrderState.PARTIALLY_FILLED);
        assertThat(open.remaining()).isEqualTo(10);
        assertThat(open.state()).isEqualTo(OrderState.NEW);
    }

    @Test
    void cannot_fill_more_than_remains() {
        assertThatThrownBy(() -> open.fill(11)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> open.fill(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cannot_cancel_a_filled_order() {
        assertThatThrownBy(() -> open.fill(10).cancel()).isInstanceOf(IllegalOrderTransition.class);
    }
}
