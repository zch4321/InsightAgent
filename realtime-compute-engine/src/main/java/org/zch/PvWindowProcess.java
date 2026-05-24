package org.zch;

import org.apache.flink.streaming.api.functions.windowing.ProcessWindowFunction;
import org.apache.flink.streaming.api.windowing.windows.TimeWindow;
import org.apache.flink.util.Collector;

public class PvWindowProcess extends ProcessWindowFunction<Long, PvResult, String, TimeWindow> {
    @Override
    public void process(
            String s,
            ProcessWindowFunction<Long, PvResult, String, TimeWindow>.Context context,
            Iterable<Long> elements,
            Collector<PvResult> out) throws Exception {
        long count = elements.iterator().next();
        long windowEnd = context.window().getEnd();
        out.collect(new PvResult(windowEnd, count));
    }
}
