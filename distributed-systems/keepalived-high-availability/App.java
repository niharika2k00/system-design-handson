import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Tiny HTTP app that runs on every node. It reports which node answered, so through the VIP we can see who currently owns it.
 * Keepalived (not this app) decides which node holds the VIP.
 */
public class App {
  private static final int PORT = Integer.parseInt(System.getenv().getOrDefault("PORT", "5000"));
  private static final String NODE_ID = System.getenv().getOrDefault("NODE_ID", "UNKNOWN");
  private static final String NODE_TYPE = System.getenv().getOrDefault("NODE_TYPE", "UNKNOWN");
  private static final String HOSTNAME = System.getenv().getOrDefault("HOSTNAME", "UNKNOWN"); // Docker sets HOSTNAME to the compose `hostname` (node1 / node2)

  public static void main(String[] args) throws IOException {
    HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), 0);

    server.createContext("/", App::rootHandler);
    server.createContext("/health", App::healthHandler);
    server.setExecutor(null);
    server.start();

    System.out.println(NODE_ID + " (" + NODE_TYPE + ") listening on port " + PORT);
  }

  private static void rootHandler(HttpExchange exchange) throws IOException {
    String body = """
        {
          "node_id": "%s",
          "node_type": "%s",
          "hostname": "%s",
          "timestamp": %d
        }
        """.formatted(NODE_ID, NODE_TYPE, HOSTNAME, System.currentTimeMillis());
    sendJson(exchange, 200, body);
  }

  private static void healthHandler(HttpExchange exchange) throws IOException {
    String body = """
        {
          "status": "healthy",
          "node_id": "%s"
        }
        """.formatted(NODE_ID);
    sendJson(exchange, 200, body);
  }

  private static void sendJson(HttpExchange exchange, int status, String message) throws IOException {
    byte[] body = message.getBytes();
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, body.length);

    OutputStream os = exchange.getResponseBody();
    os.write(body);
    os.close();
  }
}
