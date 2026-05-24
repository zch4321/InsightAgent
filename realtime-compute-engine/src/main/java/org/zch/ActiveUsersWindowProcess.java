package org.zch;

import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;

import java.util.Set;

public class ActiveUsersWindowProcess extends ProcessWindowFunction<Set<String>, ActiveUsersResult, String, TimeWindow> {
    @Override
    public void process(
            String key,
            ProcessWindowFunction<Set<String>, ActiveUsersResult, String, TimeWindow>.Context context,
            Iterable<Set<String>> elements,
            Collector<ActiveUsersResult> out) {
        Set<String> users = elements.iterator().next();
        out.collect(new ActiveUsersResult(context.window().getEnd(), users));
    }
}

