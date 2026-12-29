package dev.matchbook.engine.instrument;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstrumentTest {
    private final InstrumentRegistry registry = InstrumentRegistry.builder()
            .add("BTC-USD", "BTC", "USD", 1, 10, 4)
            .add("ETH-USD", "ETH", "USD", 5, 1, 2)
            .build();

    @Test
    void the_registry_hands_out_one_shared_instance_per_symbol() {
        assertThat(registry.get("BTC-USD")).isSameAs(registry.get("BTC-USD")).isSameAs(registry.get(0));
        assertThat(registry.all()).extracting(Instrument::symbol).containsExactly("BTC-USD", "ETH-USD");
    }

    @Test
    void ids_are_dense_and_in_registration_order() {
        assertThat(registry.get("ETH-USD").id()).isEqualTo(1);
    }

    @Test
    void duplicate_and_unknown_symbols_are_errors() {
        assertThatThrownBy(() -> InstrumentRegistry.builder().add("A", "A", "B", 1, 1, 0).add("A", "A", "B", 1, 1, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registry.get("NOPE")).isInstanceOf(IllegalArgumentException.class);
        assertThat(registry.find("NOPE")).isEmpty();
    }

    @Test
    void prices_must_be_positive_multiples_of_the_tick() {
        Instrument eth = registry.get("ETH-USD");
        assertThat(eth.isValidPrice(105)).isTrue();
        assertThat(eth.isValidPrice(103)).isFalse();
        assertThat(eth.isValidPrice(0)).isFalse();
    }

    @Test
    void quantities_must_be_positive_multiples_of_the_lot() {
        Instrument btc = registry.get("BTC-USD");
        assertThat(btc.isValidQuantity(20)).isTrue();
        assertThat(btc.isValidQuantity(25)).isFalse();
        assertThat(btc.isValidQuantity(-10)).isFalse();
    }

    @Test
    void notional_uses_the_quantity_scale() {
        Instrument btc = registry.get("BTC-USD");

        assertThat(btc.notional(6_000_000, 5_000)).isEqualTo(3_000_000);
    }

    @Test
    void notional_overflow_is_an_error_not_a_wrong_number() {
        assertThatThrownBy(() -> registry.get("BTC-USD").notional(Long.MAX_VALUE, 10))
                .isInstanceOf(ArithmeticException.class);
    }
}
