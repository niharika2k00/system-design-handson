// Run: java PollingClient.java [short|long]   (start PollingServer.java first)
// short: ask every 2s, the server answers immediately.
// long : ask, wait until the server has news, then ask again straight away.

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class PollingClient {
    static final String BASE = "http://localhost:8090";
    static final int RUN_SECONDS = 30;
    static final int SHORT_POLL_INTERVAL_MS = 2000;

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("usage: java PollingClient.java short|long");
            return;
        }
        String mode = args[0];

        long end = System.currentTimeMillis() + RUN_SECONDS * 1000L; // (now + 30s) is the duration code runs, 1000L converts seconds to milliseconds, and the L makes the math use long
        HttpClient httpClient = HttpClient.newHttpClient();

        int lastVersion = 0; // clients counter - newest event that the client has received
        int requests = 0;
        int eventsReceived = 0;
        int emptyResponses = 0; // requests that brought nothing new = wasted round trips
        long totalDelayMs = 0;

        while (System.currentTimeMillis() < end) {
            String url = mode.equals("short") ? BASE + "/short" : BASE + "/long?since=" + lastVersion;

            // build and send the GET request to the PollingServer.java
            HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url)).GET().build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            requests++;

            if (response.statusCode() == 200) {
                String[] parts = response.body().split("\\|"); // version | publishedAt | message
                int version = Integer.parseInt(parts[0]);

                // check if events published from server MORE ⬆️ than current events consumed by client
                if (version > lastVersion) {
                    eventsReceived++;
                    lastVersion = version;
                    long delayMs = System.currentTimeMillis() - Long.parseLong(parts[1]);
                    totalDelayMs += delayMs;
                    System.out.println("request " + requests + ": NEW " + parts[2] + " (received " + delayMs + " ms after it was published)");
                } else {
                    emptyResponses++;
                    System.out.println("request " + requests + ": nothing new");
                }
            } else {
                emptyResponses++;
                System.out.println("request " + requests + ": timeout, nothing new (asking again)");
            }

            if (mode.equals("short"))
                Thread.sleep(SHORT_POLL_INTERVAL_MS); // poll every 2s
        }

        long avgDelayMs = eventsReceived == 0 ? 0 : totalDelayMs / eventsReceived;
        System.out.println();
        System.out.println("mode=" + mode + " requests=" + requests + " events=" + eventsReceived + " empty=" + emptyResponses + " avg delay=" + avgDelayMs + " ms");
    }
}
