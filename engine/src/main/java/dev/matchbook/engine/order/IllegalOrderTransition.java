package dev.matchbook.engine.order;

public final class IllegalOrderTransition extends IllegalStateException {
    private static final long serialVersionUID = 1L;

    private final OrderState from;
    private final String event;

    public IllegalOrderTransition(OrderState from, String event) {
        super("cannot " + event + " an order in state " + from);
        this.from = from;
        this.event = event;
    }

    public OrderState from() {
        return from;
    }

    public String event() {
        return event;
    }
}
