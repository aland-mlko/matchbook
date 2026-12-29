package dev.matchbook.engine.event;

import dev.matchbook.engine.order.Side;

public record TradeExecuted(
        EventMeta meta,
        long tradeId,
        long price,
        long quantity,
        Side takerSide,
        TradeParty maker,
        TradeParty taker) implements EngineEvent {
}
