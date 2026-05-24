package org.zch;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SetArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.apache.flink.api.common.functions.OpenContext;
import org.apache.flink.streaming.api.functions.sink.legacy.RichSinkFunction;

public class RedisStringMetricSink extends RichSinkFunction<PvResult> {
    private final String host;
    private final int port;
    private final long ttlSeconds;

    private transient RedisClient redisClient;
    private transient StatefulRedisConnection<String, String> connection;
    private transient RedisCommands<String, String> redisCommands;

    public RedisStringMetricSink(String host, int port, long ttlSeconds) {
        this.host = host;
        this.port = port;
        this.ttlSeconds = ttlSeconds;
    }

    @Override
    public void open(OpenContext openContext) {
        RedisURI redisUri = RedisURI.Builder.redis(host, port).build();
        redisClient = RedisClient.create(redisUri);
        connection = redisClient.connect();
        redisCommands = connection.sync();
    }

    @Override
    public void invoke(PvResult value, Context context) {
        String redisKey = value.getRedisKey();
        if (redisKey == null || redisKey.isBlank()) {
            return;
        }

        String redisValue = String.valueOf(value.getCount());
        if (ttlSeconds > 0) {
            redisCommands.set(redisKey, redisValue, SetArgs.Builder.ex(ttlSeconds));
            return;
        }

        redisCommands.set(redisKey, redisValue);
    }

    @Override
    public void close() {
        if (connection != null) {
            connection.close();
        }
        if (redisClient != null) {
            redisClient.shutdown();
        }
    }
}

