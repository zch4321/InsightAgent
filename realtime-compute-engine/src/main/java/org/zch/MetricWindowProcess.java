package org.zch;

import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;

public class MetricWindowProcess extends ProcessWindowFunction<Long, PvResult, String, TimeWindow> {
    private final String metricName;
    private final String redisKeyPrefix;

    public MetricWindowProcess(String metricName, String redisKeyPrefix) {
        this.metricName = metricName;
        this.redisKeyPrefix = redisKeyPrefix;
    }

    @Override
    public void process(
            String key,
            ProcessWindowFunction<Long, PvResult, String, TimeWindow>.Context context,
            Iterable<Long> elements,
            Collector<PvResult> out) {
        long value = elements.iterator().next();
        long windowEnd = context.window().getEnd();
        out.collect(new PvResult(metricName, redisKeyPrefix + windowEnd, windowEnd, value));
    }
}

