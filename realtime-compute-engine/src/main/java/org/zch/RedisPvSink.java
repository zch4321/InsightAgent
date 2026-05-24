package org.zch;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.SetArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.apache.flink.api.common.functions.OpenContext;
import org.apache.flink.streaming.api.functions.sink.legacy.RichSinkFunction;

public class RedisPvSink extends RichSinkFunction<PvResult> {
    private final String host;
    private final int port;
    private final String keyPrefix;
    private final long ttlSeconds;

    private transient RedisClient redisClient;
    private transient StatefulRedisConnection<String, String> connection;
    private transient RedisCommands<String, String> redisCommands;

    public RedisPvSink(String host, int port, String keyPrefix, long ttlSeconds) {
        this.host = host;
        this.port = port;
        this.keyPrefix = keyPrefix;
        this.ttlSeconds = ttlSeconds;
    }

    @Override
    public void open(OpenContext openContext) throws Exception {
        RedisURI redisUri = RedisURI.Builder.redis(host, port).build();
        redisClient = RedisClient.create(redisUri);
        connection = redisClient.connect();
        redisCommands = connection.sync();
    }

    @Override
    public void invoke(PvResult value, Context context) {
        String key = keyPrefix + value.getWindowEnd();
        String redisValue = String.valueOf(value.getCount());

        if (ttlSeconds > 0) {
            redisCommands.set(key, redisValue, SetArgs.Builder.ex(ttlSeconds));
            return;
        }

        redisCommands.set(key, redisValue);
    }

    @Override
    public void close() throws Exception {
        if (connection != null) {
            connection.close();
        }
        if (redisClient != null) {
            redisClient.shutdown();
        }
    }
}

