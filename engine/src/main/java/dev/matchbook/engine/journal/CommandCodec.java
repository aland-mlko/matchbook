package dev.matchbook.engine.journal;

import dev.matchbook.engine.command.CancelOrder;
import dev.matchbook.engine.command.Command;
import dev.matchbook.engine.command.PlaceOrder;
import dev.matchbook.engine.instrument.Instrument;
import dev.matchbook.engine.instrument.InstrumentRegistry;
import dev.matchbook.engine.order.Order;
import dev.matchbook.engine.order.OrderType;
import dev.matchbook.engine.order.Side;
import dev.matchbook.engine.order.TimeInForce;

import java.util.regex.Pattern;

public final class CommandCodec {
    private static final String SEPARATOR = "|";
    private static final Pattern SPLIT = Pattern.compile(Pattern.quote(SEPARATOR));

    private final InstrumentRegistry registry;

    public CommandCodec(InstrumentRegistry registry) {
        this.registry = registry;
    }

    public String encode(Command command) {
        return switch (command) {
            case PlaceOrder place -> {
                Order o = place.order();
                yield join("P", place.sequence(), o.timestamp(), symbol(o.instrument()), o.orderId(), o.accountId(),
                        o.side(), o.type(), o.timeInForce(), o.price(), o.quantity());
            }
            case CancelOrder cancel -> join("C", cancel.sequence(), cancel.timestamp(), symbol(cancel.instrument()),
                    cancel.orderId(), cancel.accountId());
        };
    }

    public Command decode(String line) {
        String[] f = SPLIT.split(line, -1);
        try {
            return switch (f[0]) {
                case "P" -> {
                    expectFields(f, 11, line);
                    Order order = new Order(
                            Long.parseLong(f[4]), Long.parseLong(f[5]), registry.get(f[3]),
                            Side.valueOf(f[6]), OrderType.valueOf(f[7]), TimeInForce.valueOf(f[8]),
                            Long.parseLong(f[9]), Long.parseLong(f[10]), Long.parseLong(f[2]));
                    yield new PlaceOrder(Long.parseLong(f[1]), order);
                }
                case "C" -> {
                    expectFields(f, 6, line);
                    yield new CancelOrder(Long.parseLong(f[1]), Long.parseLong(f[2]), registry.get(f[3]),
                            Long.parseLong(f[4]), Long.parseLong(f[5]));
                }
                default -> throw new CorruptJournalException("unknown record type: " + line);
            };
        } catch (IllegalArgumentException e) {
            throw new CorruptJournalException("cannot decode: " + line, e);
        }
    }

    private static String symbol(Instrument instrument) {
        if (instrument.symbol().contains(SEPARATOR)) {
            throw new IllegalArgumentException("symbol must not contain " + SEPARATOR + ": " + instrument.symbol());
        }
        return instrument.symbol();
    }

    private static void expectFields(String[] fields, int count, String line) {
        if (fields.length != count) throw new CorruptJournalException("expected " + count + " fields: " + line);
    }

    private static String join(Object... values) {
        StringBuilder line = new StringBuilder();
        for (Object value : values) {
            if (!line.isEmpty()) line.append(SEPARATOR);
            line.append(value);
        }
        return line.toString();
    }
}
