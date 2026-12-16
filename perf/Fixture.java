import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.StringJoiner;
import java.util.concurrent.Executors;

public class Fixture {
    public static void main(String[] args) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8099), 32);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            String id = exchange.getRequestURI().getPath().substring(1);
            if (!id.matches("[0-9]{1,12}") || id.equals("999")) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            var json = new StringJoiner(",", "{\"feedbacks\":[", "]}");
            for (int i = 0; i < 125; i++) {
                String nm = i % 5 == 0 ? "0" : id;
                json.add("{\"id\":\"r" + i + "\",\"nmId\":" + nm
                        + ",\"productValuation\":" + (1 + i % 5)
                        + ",\"text\":\"Test review " + i + "\",\"createdDate\":\"2026-01-03T10:15:30Z\"}");
            }
            byte[] data = json.toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, data.length);
            try (var out = exchange.getResponseBody()) { out.write(data); }
        });
        server.start();
    }
}
