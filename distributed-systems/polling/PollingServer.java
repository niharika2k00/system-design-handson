// Run: java PollingServer.java   (then run PollingClient.java short|long in another terminal)
// A new event is published every 7s. Two endpoints let a client find out about it:
//   /short       -> answers immediately with the latest event (client must keep asking)
//   /long?since=N -> holds the request until an event newer than N exists, or 10s pass

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class PollingServer {
    static final int PORT = 8090;
    static final int EVENT_EVERY_MS = 7000;
    static final int LONG_POLL_TIMEOUT_MS = 10000;

    // latest event; every read and write happens inside synchronized (lock)
    static final Object lock = new Object();
    static int version = 0; // counter of how many events have been published to far
    static long publishedAt = 0;
    static String message = "none";

    static final AtomicInteger shortRequests = new AtomicInteger();
    static final AtomicInteger longRequests = new AtomicInteger();

    static void publish(String newMessage) {
        synchronized (lock) {
            version++;
            publishedAt = System.currentTimeMillis(); // epoch milliseconds
            message = newMessage;
            lock.notifyAll(); // wake every long-poll request that is waiting
        }
    }

    // must be called while holding the lock
    static String latestEvent() {
        return version + "|" + publishedAt + "|" + message;
    }

    // Short polling: read the state and answer right away, even if nothing changed
    static void handleShort(HttpExchange exchange) throws IOException {
        int requestNo = shortRequests.incrementAndGet();
        String body;
        synchronized (lock) {
            body = latestEvent();
        }

        System.out.println("short poll #" + requestNo + " -> " + body);
        send(exchange, 200, body);
    }

    // Long polling: the request thread waits until there is an event newer than `since`
    static void handleLong(HttpExchange exchange) throws IOException {
        int requestNo = longRequests.incrementAndGet();
        String query = exchange.getRequestURI().getQuery(); // since=N from the URL
        int since = query == null ? 0 : Integer.parseInt(query.split("=")[1]);
        String body = null;

        synchronized (lock) {
            long deadline = System.currentTimeMillis() + LONG_POLL_TIMEOUT_MS;
            try {
                while (version <= since) { // loop: wait() can wake up early
                    long timeLeft = deadline - System.currentTimeMillis();
                    if (timeLeft <= 0)
                        break;
                    lock.wait(timeLeft); // releases the lock while waiting
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            if (version > since)
                body = latestEvent();
        }

        if (body == null) {
            System.out.println("long poll #" + requestNo + " (since=" + since + ") -> timeout, 204");
            send(exchange, 204, "");
            return;
        }
        System.out.println("long poll #" + requestNo + " (since=" + since + ") -> " + body);
        send(exchange, 200, body);
    }

    static void send(HttpExchange exchange, int status, String body) throws IOException {
        if (status == 204) {
            exchange.sendResponseHeaders(204, -1); // -1 = no body
            exchange.close();
            return;
        }

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);

        OutputStream os = exchange.getResponseBody();
        os.write(bytes);
        os.close();
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/short", PollingServer::handleShort);
        server.createContext("/long", PollingServer::handleLong);
        server.setExecutor(Executors.newCachedThreadPool()); // default executor has 1 thread: one waiting long poll would block every other request
        server.start();
        System.out.println("server on http://localhost:" + PORT + ", new event every " + EVENT_EVERY_MS / 1000 + "s"); // event published at t=7.0s

        for (int i = 1;; i++) {
            Thread.sleep(EVENT_EVERY_MS);
            publish("event #" + i);
            System.out.println(">>> PUBLISHED event #" + i);
        }
    }
}
