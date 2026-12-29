package dev.matchbook.engine.order;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static dev.matchbook.engine.order.OrderState.CANCELLED;
import static dev.matchbook.engine.order.OrderState.FILLED;
import static dev.matchbook.engine.order.OrderState.NEW;
import static dev.matchbook.engine.order.OrderState.PARTIALLY_FILLED;
import static dev.matchbook.engine.order.OrderState.REJECTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderStateTest {
    @Test
    void a_new_order_can_fill_partly_or_fully_cancel_or_be_rejected() {
        assertThat(NEW.onFill(5)).isEqualTo(PARTIALLY_FILLED);
        assertThat(NEW.onFill(0)).isEqualTo(FILLED);
        assertThat(NEW.onCancel()).isEqualTo(CANCELLED);
        assertThat(NEW.onReject()).isEqualTo(REJECTED);
    }

    @Test
    void a_partially_filled_order_can_fill_more_or_cancel_but_not_be_rejected() {
        assertThat(PARTIALLY_FILLED.onFill(1)).isEqualTo(PARTIALLY_FILLED);
        assertThat(PARTIALLY_FILLED.onFill(0)).isEqualTo(FILLED);
        assertThat(PARTIALLY_FILLED.onCancel()).isEqualTo(CANCELLED);
        assertThatThrownBy(PARTIALLY_FILLED::onReject).isInstanceOf(IllegalOrderTransition.class);
    }

    @ParameterizedTest
    @EnumSource(value = OrderState.class, names = {"FILLED", "CANCELLED", "REJECTED"})
    void terminal_states_allow_nothing(OrderState state) {
        assertThat(state.isTerminal()).isTrue();
        assertThatThrownBy(() -> state.onFill(0))
                .isInstanceOfSatisfying(IllegalOrderTransition.class, e -> {
                    assertThat(e.from()).isEqualTo(state);
                    assertThat(e.event()).isEqualTo("fill");
                });
        assertThatThrownBy(state::onCancel).isInstanceOf(IllegalOrderTransition.class);
        assertThatThrownBy(state::onReject).isInstanceOf(IllegalOrderTransition.class);
    }

    @Test
    void open_states_are_not_terminal() {
        assertThat(NEW.isTerminal()).isFalse();
        assertThat(PARTIALLY_FILLED.isTerminal()).isFalse();
    }

    @Test
    void an_overfill_is_a_bug_not_a_state() {
        assertThatThrownBy(() -> NEW.onFill(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
