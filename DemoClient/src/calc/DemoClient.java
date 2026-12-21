package calc;

import com.google.gson.*;
import io.grpc.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

public final class DemoClient {
    public static void main(String[] args) throws Exception {
        String restHost = System.getenv().getOrDefault("REST_HOST", "172.20.10.2");
        String grpcHost = System.getenv().getOrDefault("GRPC_HOST", "172.20.10.7");
        var channel = ManagedChannelBuilder.forAddress(grpcHost,50051).usePlaintext().build();
        try {
            var stub = CalculatorGrpc.newBlockingStub(channel);
            if (args.length == 2 && args[0].equals("--id")) {
                print(fetch(stub,args[1]));
                return;
            }
            var http = HttpClient.newHttpClient();
            if (args.length == 0) args = new String[]{"2+4*7","20/4+3*2-1","10/0"};
            for (String expression : args) {
                var data = new JsonObject();
                data.addProperty("expression",expression);
                System.out.println("POST /api/tasks " + data);
                var req = HttpRequest.newBuilder(URI.create("http://" + restHost + ":8080/api/tasks"))
                    .header("Content-Type","application/json").timeout(Duration.ofSeconds(18))
                    .POST(HttpRequest.BodyPublishers.ofString(data.toString())).build();
                var reply = http.send(req,HttpResponse.BodyHandlers.ofString());
                System.out.println("HTTP " + reply.statusCode() + " " + reply.body());
                if (reply.statusCode()!=202) throw new IllegalStateException(reply.body());
                var meta = JsonParser.parseString(reply.body()).getAsJsonObject();
                var result = fetch(stub,meta.get("id").getAsString());
                if (meta.get("partition").getAsInt()!=result.getPartition() ||
                    meta.get("offset").getAsLong()!=result.getOffset() ||
                    !expression.trim().equals(result.getExpression()))
                    throw new IllegalStateException("Different record");
                print(result);
            }
        } finally { channel.shutdownNow(); }
    }

    private static TaskResult fetch(CalculatorGrpc.CalculatorBlockingStub stub,String id) throws Exception {
        var request = TaskId.newBuilder().setId(id).build();
        long end = System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
        while (true) {
            try {
                var r = stub.withDeadlineAfter(3,TimeUnit.SECONDS).getResult(request);
                if (!id.equals(r.getId())) throw new IllegalStateException("Wrong ID");
                return r;
            } catch (StatusRuntimeException ex) {
                if (ex.getStatus().getCode()!=Status.Code.NOT_FOUND || System.nanoTime()>end) throw ex;
                Thread.sleep(200);
            }
        }
    }

    private static void print(TaskResult r) {
        System.out.printf("gRPC GetResult %s partition=%d offset=%d%n%s  %s => %s%n%n",
            r.getId(),r.getPartition(),r.getOffset(),r.getStatus(),r.getExpression(),
            r.getError().isEmpty()?r.getResult():r.getError());
    }
}
