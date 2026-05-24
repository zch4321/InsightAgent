package org.zch;

import org.apache.flink.api.java.tuple.Tuple2;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AggregateTest {
    @Test
    void countAggregateSumsValues() {
        CountAggregate aggregate = new CountAggregate();
        Long accumulator = aggregate.createAccumulator();

        accumulator = aggregate.add(new Tuple2<>("global", 1L), accumulator);
        accumulator = aggregate.add(new Tuple2<>("global", 5L), accumulator);

        assertEquals(6L, aggregate.getResult(accumulator));
    }

    @Test
    void activeUsersAggregateDeduplicatesUserIds() {
        ActiveUsersAggregate aggregate = new ActiveUsersAggregate();
        Set<String> accumulator = aggregate.createAccumulator();

        accumulator = aggregate.add(event("u1"), accumulator);
        accumulator = aggregate.add(event("u1"), accumulator);
        accumulator = aggregate.add(event("u2"), accumulator);
        accumulator = aggregate.add(event(""), accumulator);

        assertEquals(Set.of("u1", "u2"), aggregate.getResult(accumulator));
    }

    private Event event(String userId) {
        Event event = new Event();
        event.setUserId(userId);
        event.setEventType("conversation");
        event.setTimestamp(1L);
        return event;
    }
}

