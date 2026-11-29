import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

public class SampleServer {
    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(5001), 0);

        server.createContext("/", SampleServer::rootHandler); // exchange -> rootHandler(exchange)

        server.setExecutor(null);
        server.start();
        System.out.println("listening on http://localhost:5001");
    }

    private static void rootHandler(HttpExchange exchange) throws IOException {
        send(exchange, 200, "success");
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] msg = body.getBytes();
        exchange.sendResponseHeaders(status, msg.length);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");

        OutputStream os = exchange.getResponseBody();
        os.write(msg);
        os.close();
    }
}

/*
server.setExecutor(null) ->
    The executor decides which threads run the handlers. `null` uses the default (single thread) that handles requests one at a time. Hence, if a handler is slow, every other request waits.

    server.setExecutor(Executors.newFixedThreadPool(10));            // 10 parallel requests
    server.setExecutor(Executors.newVirtualThreadPerTaskExecutor()); // Java 21, thread per request


server.start() -> listening in a background thread and returns immediately.

HttpServer.create(new InetSocketAddress("0.0.0.0", PORT), backlog) ->
    InetSocketAddress(host, port) "0.0.0.0" means listen on all network interfaces.
    "localhost" / 127.0.0.1 would only accept requests from inside the same container, so nginx couldn't reach it and the demo would break.

    backlog (0): max queue size for pending connections
*/
