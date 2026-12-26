package demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static java.util.concurrent.TimeUnit.*;

// Uma instância por execução do JMeter. Apenas a thread leitora acessa o consumer.
public final class DemoTracker {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String COMPLETED = "plataforma-decisao.decisions.evaluate.completed";
    private final Map<String, Motor> motors = new LinkedHashMap<>();
    private final Map<String, Request> requests = new HashMap<>();
    private final Path directory;
    private final CompletableFuture<Void> ready = new CompletableFuture<>();
    private final CompletableFuture<Void> done = new CompletableFuture<>();
    private volatile boolean finish;

    private record Request(String id, Motor motor, long start) {}

    private static final class Motor {
        final String type;
        final String key;
        final boolean async;
        int sent, received, errors, duplicates, invalid;
        final Map<Integer,Integer> inputs = new TreeMap<>();
        final Map<Integer,Integer> replies = new TreeMap<>();
        final List<Long> micros = new ArrayList<>();

        Motor(String type, String key, boolean async) {
            this.type = type;
            this.key = key;
            this.async = async;
        }

        Map<String, Object> snapshot(boolean closed) {
            var sorted = new ArrayList<>(micros);
            sorted.sort(null);
            int outstanding = sent - received - errors;
            var row = new LinkedHashMap<String, Object>();
            row.put("engineType", type);
            row.put("engineKey", key);
            row.put("async", async);
            if (async) {
                row.put("inputPartitions", Map.copyOf(inputs));
                row.put("replyPartitions", Map.copyOf(replies));
            }
            row.put("sent", sent);
            row.put("received", received);
            row.put("errors", errors);
            row.put("invalid", invalid);
            row.put("duplicates", duplicates);
            row.put("missing", closed ? outstanding : 0);
            row.put("pending", closed ? 0 : outstanding);
            row.put("p95Ms", percentile(sorted, 95));
            row.put("p99Ms", percentile(sorted, 99));
            return row;
        }

        static Double percentile(List<Long> sorted, int p) {
            if (sorted.isEmpty()) return null;
            return sorted.get((int)Math.ceil(sorted.size() * (p / 100.0)) - 1) / 1000.0;
        }
    }

    public DemoTracker(String location) {
        directory = Path.of(location);
        add("NATIVE", "elegibilidade-credito-pf", false);
        add("NATIVE", "analise-fraude-transacao", true);
        add("APACHE_KIE_DMN", "credito-scorecard-dmn", false);
        add("APACHE_KIE_DMN", "elegibilidade-seguro-dmn", true);
    }

    private void add(String type, String key, boolean async) {
        motors.put(key, new Motor(type, key, async));
    }

    public synchronized void http(String label, boolean success, long elapsedMs) {
        int marker = label.indexOf("_SYNC_");
        if (marker < 0) return;
        Motor motor = motors.get(label.substring(marker + 6));
        if (motor == null || motor.async) return;
        motor.sent++;
        if (success) {
            motor.received++;
            motor.micros.add(elapsedMs * 1000);
        } else motor.errors++;
    }

    public synchronized void begin(String key, String correlation, String id) {
        Motor motor = motors.get(key);
        if (motor == null) return;
        requests.put(correlation, new Request(id, motor, System.nanoTime()));
        motor.sent++;
    }

    public synchronized void failed(String correlation) {
        Request request = requests.remove(correlation);
        if (request != null && request.start != 0) request.motor.errors++;
    }

    public synchronized void published(String correlation, int partition) {
        Request request = requests.get(correlation);
        if (request != null) request.motor.inputs.merge(partition, 1, Integer::sum);
    }

    synchronized void receive(JsonNode event, long now, int partition, String expectedKey) {
        String correlation = event.path("correlationId").asText();
        Request request = requests.get(correlation);
        if (request == null || !COMPLETED.equals(event.path("eventType").asText())) return;
        Motor motor = request.motor;
        if (!motor.key.equals(expectedKey)) return;
        JsonNode payload = event.path("payload");
        if (!request.id.equals(payload.path("requestId").asText())
                || !motor.key.equals(payload.path("engineKey").asText())
                || !motor.type.equals(payload.path("engineType").asText())) return;
        if (request.start == 0) {
            motor.duplicates++;
            return;
        }
        requests.put(correlation, new Request(request.id, motor, 0));
        motor.received++;
        motor.replies.merge(partition, 1, Integer::sum);
        if (!payload.path("matched").asBoolean() || !payload.path("decisionId").isTextual()) motor.invalid++;
        motor.micros.add(NANOSECONDS.toMicros(now - request.start));
    }

    synchronized List<Map<String, Object>> snapshot(boolean closed) {
        return motors.values().stream().map(m -> m.snapshot(closed)).toList();
    }

    private void write(boolean closed) throws IOException {
        var tmp = directory.resolve("rodada.tmp");
        var dest = directory.resolve("rodada.json");
        JSON.writeValue(tmp.toFile(), Map.of("runId", directory.getFileName().toString(),
            "updatedAt", Instant.now().toString(), "closed", closed, "motors", snapshot(closed)));
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return;
            } catch (IOException ex) {
                try {
                    Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
                    return;
                } catch (IOException fallbackEx) {
                    last = fallbackEx;
                    try { Thread.sleep(20L); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw fallbackEx;
                    }
                }
            }
        }
        if (last != null) throw last;
    }

    public void start(String bootstrap, String nativeReply, String dmnReply) throws Exception {
        Thread.ofPlatform().daemon().name("respostas-demo").start(() -> {
            try {
                observe(bootstrap, Map.of(nativeReply, "analise-fraude-transacao", dmnReply, "elegibilidade-seguro-dmn"));
                done.complete(null);
            } catch (Exception failure) {
                ready.completeExceptionally(failure);
                done.completeExceptionally(failure);
            }
        });
        ready.get(35, SECONDS);
    }

    private void observe(String bootstrap, Map<String, String> topics) throws Exception {
        var config = new Properties();
        config.put("bootstrap.servers", bootstrap);
        config.put("enable.auto.commit", "false");
        config.put("key.deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        config.put("value.deserializer", "org.apache.kafka.common.serialization.StringDeserializer");
        config.put("default.api.timeout.ms", "25000");
        try (var consumer = new KafkaConsumer<String, String>(config)) {
            var partitions = new ArrayList<TopicPartition>();
            for (String topic : topics.keySet()) {
                var metadata = consumer.partitionsFor(topic);
                DemoTopics.checkCount(topic, metadata.size());
                metadata.forEach(p -> partitions.add(new TopicPartition(topic, p.partition())));
            }
            consumer.assign(partitions);
            consumer.endOffsets(partitions).forEach((tp, offset) -> consumer.seek(tp, offset));
            write(false);
            ready.complete(null);
            long next = System.nanoTime() + SECONDS.toNanos(1);
            long deadline = 0;
            while (true) {
                var records = consumer.poll(Duration.ofMillis(100));
                long now = System.nanoTime();
                for (var record : records) {
                    if (record.value() == null) continue;
                    try {
                        JsonNode event = JSON.readTree(record.value());
                        if (event != null) receive(event, now, record.partition(), topics.get(record.topic()));
                    } catch (IOException unrelated) {
                        // Um registro sem envelope válido não pode ser atribuído à rodada.
                    }
                }
                if (finish && deadline == 0) deadline = now + SECONDS.toNanos(10);
                if (deadline != 0 && now >= deadline) break;
                if (now >= next) {
                    write(false);
                    next = now + SECONDS.toNanos(1);
                }
            }
            write(true);
        }
    }

    public void close() throws Exception {
        finish = true;
        done.get(30, SECONDS);
    }
}
