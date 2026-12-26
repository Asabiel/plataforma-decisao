package demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

// Executável com java -ea usando o mesmo classpath da demo.
public final class DemoTrackerTest {
    public static void main(String[] args) {
        var tracker = new DemoTracker(".");
        var json = new ObjectMapper();
        String key = "analise-fraude-transacao";
        tracker.begin("motor-desconhecido", "ignored", "id0");
        tracker.begin(key, "one", "id1");
        tracker.begin(key, "two", "id2");
        tracker.begin(key, "three", "id3");
        tracker.failed("three");
        var event = json.createObjectNode();
        event.put("eventType", "plataforma-decisao.decisions.evaluate.completed");
        event.put("correlationId", "other");
        var payload = event.putObject("payload");
        payload.put("engineType", "NATIVE").put("engineKey", key).put("requestId", "id1")
               .put("decisionId", "result").put("matched", true);
        tracker.receive(event, System.nanoTime(), 3, key);
        event.put("correlationId", "one");
        payload.put("requestId", "other");
        tracker.receive(event, System.nanoTime(), 3, key);
        payload.put("requestId", "id1").put("engineKey", "other");
        tracker.receive(event, System.nanoTime(), 3, key);
        assert tracker.snapshot(false).get(1).get("pending").equals(2);
        payload.put("engineKey", key);
        tracker.receive(event, System.nanoTime(), 1, "elegibilidade-seguro-dmn");
        assert tracker.snapshot(false).get(1).get("pending").equals(2);
        tracker.receive(event, System.nanoTime(), 3, key);
        tracker.receive(event, System.nanoTime(), 3, key);
        tracker.published("one", 4); // o retorno pode chegar antes do ACK
        Map<String, Object> async = tracker.snapshot(true).get(1);
        assert async.get("inputPartitions").equals(Map.of(4, 1));
        assert async.get("replyPartitions").equals(Map.of(3, 1));
        DemoTopics.checkCount(key, 5);
        for (int count : new int[]{0, 1, 4, 6}) {
            try {
                DemoTopics.checkCount(key, count);
                throw new AssertionError("Contagem inválida aceita");
            } catch (IllegalStateException expected) {
                assert expected.getMessage().contains(key);
            }
        }
        assert async.get("sent").equals(3);
        assert async.get("received").equals(1);
        assert async.get("errors").equals(1);
        assert async.get("duplicates").equals(1);
        assert async.get("missing").equals(1);
        assert async.get("pending").equals(0);
        assert async.get("p95Ms").equals(async.get("p99Ms"));
        for (int i = 1; i <= 100; i++) tracker.http("NATIVE_SYNC_elegibilidade-credito-pf", true, i);
        tracker.http("NATIVE_SYNC_elegibilidade-credito-pf", false, 1000);
        var http = tracker.snapshot(true).getFirst();
        assert http.get("errors").equals(1);
        assert http.get("p95Ms").equals(95.0);
        assert http.get("p99Ms").equals(99.0);
        assert new DemoTracker(".").snapshot(false).get(0).get("sent").equals(0);
        System.out.println("Correlacao, isolamento, duplicatas, falhas, ausencias e percentis OK");
    }
}
