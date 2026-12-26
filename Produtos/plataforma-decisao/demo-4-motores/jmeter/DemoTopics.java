package demo;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.TopicExistsException;

import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.stream.IntStream;

// Apenas tópicos locais da demo. Não altera, reduz ou exclui tópicos preexistentes.
public final class DemoTopics {
    static final int COUNT = 5;
    private static final String PREFIX = "plataforma-decisao.demo.";

    static void checkCount(String topic, int count) {
        if (count != COUNT) {
            throw new IllegalStateException(topic + " possui " + count + " partições. Esperadas " + COUNT);
        }
    }

    static void prepare(Admin admin, List<String> topics) throws Exception {
        var result = admin.createTopics(topics.stream().map(t -> new NewTopic(t, COUNT, (short) 1)).toList());
        for (var entry : result.values().entrySet()) {
            try {
                entry.getValue().get();
            } catch (ExecutionException e) {
                if (!(e.getCause() instanceof TopicExistsException)) throw e;
            }
        }
        var descriptions = admin.describeTopics(topics).allTopicNames().get();
        for (var topic : topics) {
            int count = descriptions.get(topic).partitions().size();
            checkCount(topic, count);
            System.out.println(topic + " -> " + count + " partições");
        }
    }

    static void awaitAssignments(Admin admin, Map<String,String> inputs) throws Exception {
        long until = System.nanoTime() + java.time.Duration.ofSeconds(75).toNanos();
        var waiting = new HashSet<>(inputs.keySet());
        while (System.nanoTime() < until) {
            waiting.clear();
            var descriptions = admin.describeConsumerGroups(inputs.keySet()).describedGroups();
            for (var entry : descriptions.entrySet()) {
                var group = entry.getKey();
                var topic = inputs.get(group);
                var expected = new HashSet<TopicPartition>();
                IntStream.range(0, COUNT).forEach(i -> expected.add(new TopicPartition(topic, i)));
                try {
                    var members = entry.getValue().get().members();
                    if (members.size() != COUNT || !members.stream().allMatch(m ->
                            m.assignment().topicPartitions().size() == 1 &&
                            expected.remove(m.assignment().topicPartitions().iterator().next()))) {
                        waiting.add(group);
                    }
                } catch (ExecutionException e) {
                    if (!(e.getCause() instanceof org.apache.kafka.common.errors.GroupIdNotFoundException)) throw e;
                    waiting.add(group);
                }
            }
            if (waiting.isEmpty()) {
                inputs.forEach((group, topic) -> System.out.println(group + " -> " + COUNT + " consumidores em " + topic));
                return;
            }
            Thread.sleep(1000);
        }
        throw new IllegalStateException("Atribuição incompleta: " + waiting);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || args[1].equals(args[2])) throw new IllegalArgumentException("Ação e dois motores distintos obrigatórios");
        var topics = new ArrayList<String>();
        var inputs = new LinkedHashMap<String,String>();
        for (var key : List.of(args[1], args[2])) {
            if (!key.matches("[a-z0-9-]+")) throw new IllegalArgumentException(key);
            String base = PREFIX + key;
            topics.add(base + ".input.v1");
            topics.add(base + ".evaluated.v1");
            inputs.put(base, base + ".input.v1");
        }
        try (var admin = Admin.create(Map.of("bootstrap.servers", "localhost:9092", "default.api.timeout.ms", "30000"))) {
            switch (args[0]) {
                case "prepare" -> prepare(admin, topics);
                case "ready" -> awaitAssignments(admin, inputs);
                default -> throw new IllegalArgumentException(args[0]);
            }
        }
    }
}
