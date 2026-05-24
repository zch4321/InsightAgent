package org.zch;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.flink.api.common.functions.OpenContext;
import org.apache.flink.api.common.functions.RichFlatMapFunction;
import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.api.common.serialization.SimpleStringSchema;
import org.apache.flink.api.common.typeinfo.Types;
import org.apache.flink.api.java.tuple.Tuple2;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.connector.kafka.source.enumerator.initializer.OffsetsInitializer;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.windowing.assigners.TumblingEventTimeWindows;
import org.apache.flink.util.Collector;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

public class RealtimePVJob {
    private static final String CONVERSATION_EVENT_TYPE = "conversation";
    private static final String GLOBAL_KEY = "global";

    public static void main(String[] args) throws Exception {
        Map<String, String> params = parseArgs(args);

        String kafkaBootstrapServers = get(params, "kafka.bootstrap.servers", "localhost:9092");
        String kafkaTopic = get(params, "kafka.topic", "data-collect-events");
        String kafkaGroupId = get(params, "kafka.group.id", "live-insight-processor");
        String redisHost = get(params, "redis.host", "localhost");
        int redisPort = Integer.parseInt(get(params, "redis.port", "6379"));
        long oneMinuteTtlSeconds = Long.parseLong(get(params, "redis.one-minute.ttl.seconds", "180"));
        long fiveMinuteTtlSeconds = Long.parseLong(get(params, "redis.five-minute.ttl.seconds", "600"));

        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.enableCheckpointing(10_000L);

        KafkaSource<String> kafkaSource = KafkaSource.<String>builder()
                .setBootstrapServers(kafkaBootstrapServers)
                .setTopics(kafkaTopic)
                .setGroupId(kafkaGroupId)
                .setValueOnlyDeserializer(new SimpleStringSchema())
                .setStartingOffsets(startingOffsets(get(params, "kafka.starting.offset", "latest")))
                .build();

        WatermarkStrategy<Event> strategy = WatermarkStrategy
                .<Event>forBoundedOutOfOrderness(Duration.ofSeconds(5))
                .withTimestampAssigner((event, timestamp) -> event.getTimestamp());

        DataStream<Event> conversationStream = env.fromSource(
                        kafkaSource,
                        WatermarkStrategy.noWatermarks(),
                        "kafka-source")
                .flatMap(new ParseEventFunction())
                .filter(event -> event.getTimestamp() > 0)
                .assignTimestampsAndWatermarks(strategy)
                .filter(event -> CONVERSATION_EVENT_TYPE.equals(event.getEventType()) || event.isConversationEvent());

        DataStream<PvResult> pvResultStream = conversationStream
                .map(event -> new Tuple2<>(GLOBAL_KEY, 1L))
                .returns(Types.TUPLE(Types.STRING, Types.LONG))
                .keyBy(value -> value.f0)
                .window(TumblingEventTimeWindows.of(Duration.ofMinutes(1)))
                .aggregate(
                        new CountAggregate(),
                        new MetricWindowProcess("pv", "realtime:pv:")
                );

        DataStream<PvResult> tokenResultStream = conversationStream
                .map(event -> new Tuple2<>(GLOBAL_KEY, Math.max(0L, event.getTokensUsed())))
                .returns(Types.TUPLE(Types.STRING, Types.LONG))
                .keyBy(value -> value.f0)
                .window(TumblingEventTimeWindows.of(Duration.ofMinutes(1)))
                .aggregate(
                        new CountAggregate(),
                        new MetricWindowProcess("tokens", "realtime:tokens:")
                );

        DataStream<ActiveUsersResult> activeUsersResultStream = conversationStream
                .keyBy(event -> GLOBAL_KEY)
                .window(TumblingEventTimeWindows.of(Duration.ofMinutes(5)))
                .aggregate(
                        new ActiveUsersAggregate(),
                        new ActiveUsersWindowProcess()
                );

        pvResultStream.print("PV Result");
        tokenResultStream.print("Token Result");
        activeUsersResultStream.print("Active Users Result");

        pvResultStream.addSink(new RedisStringMetricSink(redisHost, redisPort, oneMinuteTtlSeconds));
        tokenResultStream.addSink(new RedisStringMetricSink(redisHost, redisPort, oneMinuteTtlSeconds));
        activeUsersResultStream.addSink(new RedisActiveUsersSink(redisHost, redisPort, fiveMinuteTtlSeconds));

        env.execute("Live Insight Processor");
    }

    private static OffsetsInitializer startingOffsets(String offset) {
        if ("earliest".equalsIgnoreCase(offset)) {
            return OffsetsInitializer.earliest();
        }
        return OffsetsInitializer.latest();
    }

    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> params = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                continue;
            }

            String keyValue = arg.substring(2);
            int separator = keyValue.indexOf('=');
            if (separator > 0) {
                params.put(keyValue.substring(0, separator), keyValue.substring(separator + 1));
                continue;
            }

            if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                params.put(keyValue, args[++i]);
            }
        }
        return params;
    }

    private static String get(Map<String, String> params, String key, String defaultValue) {
        return params.getOrDefault(key, defaultValue);
    }

    private static class ParseEventFunction extends RichFlatMapFunction<String, Event> {
        private transient ObjectMapper mapper;

        @Override
        public void open(OpenContext openContext) {
            mapper = new ObjectMapper();
        }

        @Override
        public void flatMap(String json, Collector<Event> out) {
            try {
                Event event = mapper.readValue(json, Event.class);
                if (event.getEventType() == null || event.getEventType().isBlank()) {
                    event.setEventType(event.getEvent());
                }
                out.collect(event);
            } catch (Exception ignored) {
                // Drop malformed tracking events during stream cleansing.
            }
        }
    }
}