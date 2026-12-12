# Short Polling vs Long Polling (Java)

Two ways for a client to learn about new data over plain HTTP, without WebSockets.
JDK only (`HttpServer`, `HttpClient`), no dependencies.

The server publishes a new event every **7s**. The client wants to see it as soon as possible.

| | Short polling | Long polling |
|---|---|---|
| Client | Asks every 2s | Asks, waits for the answer, asks again right away |
| Server | Answers **immediately**, even if nothing changed | **Holds** the request until there is a newer event or 10s pass |
| Empty responses | Many (wasted round trips) | Almost none (only on timeout) |
| Delay | Up to one poll interval (0–2s) | Near zero |
| Cost | Lots of requests | One open request per client, held on a server thread |

## Files

| File | Purpose |
|---|---|
| `PollingServer.java` | `/short` answers with the latest event. `/long?since=N` waits until an event newer than `N` exists (or 10s timeout, `204`) |
| `PollingClient.java` | Polls in `short` or `long` mode for 30s, prints each response and a summary |

## Run

Requires JDK 11+ (single-file `java X.java` launch, no compile step).

Terminal 1:

```bash
java PollingServer.java
```

Terminal 2:

```bash
java PollingClient.java short
```

Terminal 3:

```bash
java PollingClient.java long
```

## Sample output

```text
--- short ---
request 1: nothing new
request 2: nothing new
request 3: NEW event #1 (received 78 ms after it was published)
request 4: nothing new
...
mode=short requests=15 events=4 empty=11 avg delay=615 ms

--- long ---
request 1: NEW event #1 (received 19 ms after it was published)
request 2: NEW event #2 (received 1 ms after it was published)
...
mode=long requests=5 events=5 empty=0 avg delay=5 ms
```

Short polling sent 3× the requests, 11 of them empty, and still saw events ~600 ms late.

## How long polling works on the server

```java
synchronized (lock) {
    while (version <= since) {   // nothing newer than what the client has
        lock.wait(timeLeft);     // park this request thread, release the lock
    }
}
// publish() calls lock.notifyAll() -> every waiting request wakes and replies
```

- `since` = last version the client saw, so it never misses or repeats an event
- Timeout (10s) returns `204`; client just asks again. Keeps proxies/LBs from killing idle requests
- Server uses a cached thread pool: the default single-thread executor would block every request behind one waiting long poll

## Try

- Set `EVENT_EVERY_MS = 15000` in the server to see long-poll timeouts (`204`) between events
- Set `SHORT_POLL_INTERVAL_MS = 200` in the client: lower delay, but far more empty requests
- Run several long-poll clients at once: one publish wakes all of them together
