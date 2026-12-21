package calc;

import com.google.gson.*;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.*;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.StringSerializer;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class RestProducer {
    private static final Gson JSON = new Gson();
    private static final String TOPIC = "calc-tasks";

    public static void main(String[] args) throws Exception {
        Properties p = new Properties();
        String kafkaHost = System.getenv().getOrDefault("KAFKA_HOST", "172.20.10.6");
        p.put("bootstrap.servers", kafkaHost + ":9092");
        p.put("key.serializer", StringSerializer.class.getName());
        p.put("value.serializer", StringSerializer.class.getName());
        p.put("acks", "all");
        p.put("enable.idempotence", "true");
        p.put("max.block.ms", "5000");
        p.put("request.timeout.ms", "3000");
        p.put("delivery.timeout.ms", "8000");
        var http = HttpServer.create(new InetSocketAddress("0.0.0.0", 8080), 0);
        var producer = new KafkaProducer<String,String>(p);
        http.createContext("/api/tasks", x -> {
            try (x) { handle(x, producer); }
        });
        var pool = Executors.newFixedThreadPool(4);
        http.setExecutor(pool);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            http.stop(1);
            pool.shutdown();
            producer.close();
        }));
        http.start();
        System.out.println("REST POST http://172.20.10.2:8080/api/tasks");
    }

    private static void handle(HttpExchange x, KafkaProducer<String,String> producer) throws IOException {
        if (!x.getRequestURI().getPath().equals("/api/tasks")) {
            reply(x, 404, Map.of("error","Unknown path"));
            return;
        }
        if (!x.getRequestMethod().equals("POST")) {
            x.getResponseHeaders().set("Allow","POST");
            reply(x, 405, Map.of("error","Use POST"));
            return;
        }
        byte[] body = x.getRequestBody().readNBytes(4097);
        if (body.length > 4096) { reply(x,413,Map.of("error","Body too large")); return; }
        String expression;
        try {
            var json = JsonParser.parseString(new String(body, UTF_8)).getAsJsonObject();
            var field = json.getAsJsonPrimitive("expression");
            if (field == null || !field.isString()) throw new IllegalArgumentException();
            expression = field.getAsString().trim();
            if (expression.isEmpty() || expression.length() > 160) throw new IllegalArgumentException();
        } catch (RuntimeException ex) {
            reply(x,400,Map.of("error","Expected expression string, 1..160 characters"));
            return;
        }
        String id = UUID.randomUUID().toString();
        RecordMetadata meta;
        try {
            meta = producer.send(new ProducerRecord<>(TOPIC, id, expression)).get();
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            System.err.println(ex);
            reply(x,503,Map.of("error","Kafka did not confirm delivery"));
            return;
        }
        System.out.printf("Sent %s %s partition=%d offset=%d%n",id,expression,meta.partition(),meta.offset());
        reply(x,202,Map.of("id",id,"status","ACCEPTED","partition",meta.partition(),"offset",meta.offset()));
    }

    private static void reply(HttpExchange x, int code, Object data) throws IOException {
        byte[] bytes = JSON.toJson(data).getBytes(UTF_8);
        x.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
        x.sendResponseHeaders(code,bytes.length);
        x.getResponseBody().write(bytes);
    }
}
