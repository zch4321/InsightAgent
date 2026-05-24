package org.zch;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.apache.flink.api.common.functions.OpenContext;
import org.apache.flink.streaming.api.functions.sink.legacy.RichSinkFunction;

import java.util.Set;

public class RedisActiveUsersSink extends RichSinkFunction<ActiveUsersResult> {
    private static final String UV_KEY_PREFIX = "realtime:uv:";
    private static final String ACTIVE_USERS_KEY_PREFIX = "realtime:active-users:";

    private final String host;
    private final int port;
    private final long ttlSeconds;

    private transient RedisClient redisClient;
    private transient StatefulRedisConnection<String, String> connection;
    private transient RedisCommands<String, String> redisCommands;

    public RedisActiveUsersSink(String host, int port, long ttlSeconds) {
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
    public void invoke(ActiveUsersResult value, Context context) {
        long windowEnd = value.getWindowEnd();
        Set<String> userIds = value.getUserIds();

        String uvKey = UV_KEY_PREFIX + windowEnd;
        String activeUsersKey = ACTIVE_USERS_KEY_PREFIX + windowEnd;

        redisCommands.set(uvKey, String.valueOf(userIds.size()));
        redisCommands.del(activeUsersKey);
        if (!userIds.isEmpty()) {
            redisCommands.sadd(activeUsersKey, userIds.toArray(new String[0]));
        }

        if (ttlSeconds > 0) {
            redisCommands.expire(uvKey, ttlSeconds);
            redisCommands.expire(activeUsersKey, ttlSeconds);
        }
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

