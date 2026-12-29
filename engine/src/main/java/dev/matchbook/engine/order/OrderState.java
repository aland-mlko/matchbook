package dev.matchbook.engine.order;

public enum OrderState {
    NEW {
        @Override
        public OrderState onFill(long remainingAfterFill) {
            return afterFill(remainingAfterFill);
        }

        @Override
        public OrderState onCancel() {
            return CANCELLED;
        }

        @Override
        public OrderState onReject() {
            return REJECTED;
        }
    },

    PARTIALLY_FILLED {
        @Override
        public OrderState onFill(long remainingAfterFill) {
            return afterFill(remainingAfterFill);
        }

        @Override
        public OrderState onCancel() {
            return CANCELLED;
        }
    },

    FILLED,
    CANCELLED,
    REJECTED;

    public OrderState onFill(long remainingAfterFill) {
        throw new IllegalOrderTransition(this, "fill");
    }

    public OrderState onCancel() {
        throw new IllegalOrderTransition(this, "cancel");
    }

    public OrderState onReject() {
        throw new IllegalOrderTransition(this, "reject");
    }

    public boolean isTerminal() {
        return this == FILLED || this == CANCELLED || this == REJECTED;
    }

    private static OrderState afterFill(long remainingAfterFill) {
        if (remainingAfterFill < 0) throw new IllegalArgumentException("overfill: remaining " + remainingAfterFill);
        return remainingAfterFill == 0 ? FILLED : PARTIALLY_FILLED;
    }
}
