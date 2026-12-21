package calc;

import io.grpc.*;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.stub.StreamObserver;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.WakeupException;
import org.apache.kafka.common.serialization.StringDeserializer;

public final class GrpcConsumer extends CalculatorGrpc.CalculatorImplBase {
    private static final Path DIR = Path.of(System.getProperty("user.home"),".aiprp-calc","results");

    @Override public void getResult(TaskId request, StreamObserver<TaskResult> response) {
        String id = request.getId();
        if (!id.matches("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")) {
            response.onError(Status.INVALID_ARGUMENT.withDescription("Invalid UUID").asRuntimeException());
            return;
        }
        try {
            response.onNext(TaskResult.parseFrom(Files.readAllBytes(DIR.resolve(id))));
            response.onCompleted();
        } catch (NoSuchFileException ex) {
            response.onError(Status.NOT_FOUND.withDescription("No result yet").asRuntimeException());
        } catch (IOException ex) {
            response.onError(Status.INTERNAL.withDescription("Cannot read result").asRuntimeException());
        }
    }

    private static void process(ConsumerRecord<String,String> record) throws IOException {
        String id = record.key();
        if (id == null || !id.matches("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}") || record.value()==null) {
            System.err.println("Skipped foreign record " + record.partition() + "/" + record.offset());
            return;
        }
        var result = TaskResult.newBuilder().setId(id).setExpression(record.value())
            .setPartition(record.partition()).setOffset(record.offset());
        try {
            result.setResult(Expression.evaluate(record.value())).setStatus("COMPLETED");
        } catch (ArithmeticException | IllegalArgumentException ex) {
            result.setStatus("ERROR").setError(ex.getMessage());
        }
        Path temp = Files.createTempFile(DIR,"task-", ".tmp");
        try {
            Files.write(temp,result.build().toByteArray());
            Files.move(temp,DIR.resolve(id),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
        System.out.printf("Consumed %s partition=%d offset=%d %s %s%n", id, record.partition(),
            record.offset(),result.getStatus(),result.getError().isEmpty()?result.getResult():result.getError());
    }

    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? 50051 : Integer.parseInt(args[0]);
        Files.createDirectories(DIR);
        Properties p = new Properties();
        String kafkaHost = System.getenv().getOrDefault("KAFKA_HOST", "172.20.10.6");
        p.put("bootstrap.servers", kafkaHost + ":9092");
        p.put("group.id","calc-group");
        p.put("client.id","consumer-" + port);
        p.put("enable.auto.commit","false");
        p.put("auto.offset.reset","earliest");
        p.put("key.deserializer",StringDeserializer.class.getName());
        p.put("value.deserializer",StringDeserializer.class.getName());
        p.put("session.timeout.ms","10000");
        var server = NettyServerBuilder.forAddress(new InetSocketAddress("0.0.0.0",port))
            .addService(new GrpcConsumer()).build().start();
        System.out.println("gRPC 0.0.0.0:" + port);
        try (var consumer = new KafkaConsumer<String,String>(p)) {
            Thread main = Thread.currentThread();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                consumer.wakeup();
                try { main.join(5000); } catch (InterruptedException ignored) { }
            }));
            consumer.subscribe(List.of("calc-tasks"), new ConsumerRebalanceListener() {
                public void onPartitionsRevoked(Collection<TopicPartition> parts) {
                    System.out.println(port + " revoked " + parts);
                }
                public void onPartitionsAssigned(Collection<TopicPartition> parts) {
                    System.out.println(port + " assigned " + parts);
                }
            });
            while (true) {
                var records = consumer.poll(Duration.ofMillis(1000));
                if (records.isEmpty()) continue;
                for (var record : records) process(record);
                consumer.commitSync();
                System.out.println("Offset committed");
            }
        } catch (WakeupException stop) {
            System.out.println("Consumer stopped");
        } finally { server.shutdownNow(); }
    }
}
