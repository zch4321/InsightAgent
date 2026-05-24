package org.zch;

public class PvResult {
    private String metricName;
    private String redisKey;
    private long windowEnd;
    private long count;

    public PvResult() {
    }

    public PvResult(long windowEnd, long count) {
        this(null, null, windowEnd, count);
    }

    public PvResult(String metricName, String redisKey, long windowEnd, long count) {
        this.metricName = metricName;
        this.redisKey = redisKey;
        this.windowEnd = windowEnd;
        this.count = count;
    }

    public String getMetricName() {
        return metricName;
    }

    public void setMetricName(String metricName) {
        this.metricName = metricName;
    }

    public String getRedisKey() {
        return redisKey;
    }

    public void setRedisKey(String redisKey) {
        this.redisKey = redisKey;
    }

    public long getWindowEnd() {
        return windowEnd;
    }

    public void setWindowEnd(long windowEnd) {
        this.windowEnd = windowEnd;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }

    @Override
    public String toString() {
        return "PvResult{" +
                "metricName='" + metricName + '\'' +
                ", redisKey='" + redisKey + '\'' +
                ", windowEnd=" + windowEnd +
                ", count=" + count +
                '}';
    }
}