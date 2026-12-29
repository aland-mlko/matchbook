package dev.matchbook.engine.event;

public record TradeParty(long orderId, long accountId, long remaining, long fee) {
}
