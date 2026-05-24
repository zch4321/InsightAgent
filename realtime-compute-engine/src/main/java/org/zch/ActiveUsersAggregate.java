package org.zch;

import org.apache.flink.api.common.functions.AggregateFunction;

import java.util.HashSet;
import java.util.Set;

public class ActiveUsersAggregate implements AggregateFunction<Event, Set<String>, Set<String>> {
    @Override
    public Set<String> createAccumulator() {
        return new HashSet<>();
    }

    @Override
    public Set<String> add(Event value, Set<String> accumulator) {
        if (value.getUserId() != null && !value.getUserId().isBlank()) {
            accumulator.add(value.getUserId());
        }
        return accumulator;
    }

    @Override
    public Set<String> getResult(Set<String> accumulator) {
        return accumulator;
    }

    @Override
    public Set<String> merge(Set<String> a, Set<String> b) {
        a.addAll(b);
        return a;
    }
}

