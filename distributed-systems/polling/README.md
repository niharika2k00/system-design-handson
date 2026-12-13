# Short Polling vs Long Polling (Java)

Two ways for a client to learn about new data over plain HTTP, without WebSockets.
JDK only (`HttpServer`, `HttpClient`), no dependencies.

## The setup

- The server publishes **a new event every 7s** (`event #1`, `#2`, ...)
- The client wants to see each event **as soon as possible**, with **as few requests as possible**
- Same server, two endpoints, two client modes:
  - **Short polling** → client asks **every 2s**
  - **Long polling** → client asks, server **holds the request up to 10s**

## Short polling flow

The client keeps asking on a timer. The server answers immediately, news or not.

```text
t=0s   client asks   → server: "latest is event #0"     (nothing new)
t=2s   client asks   → server: "latest is event #0"     (nothing new)
t=4s   client asks   → server: "latest is event #0"     (nothing new)
t=6s   client asks   → server: "latest is event #0"     (nothing new)
t=7s                   server publishes event #1
t=8s   client asks   → server: "latest is event #1"     NEW (1s late)
t=10s  client asks   → server: "latest is event #1"     (nothing new)
...
```

- Client sleeps **2s** between requests
- Most replies are empty → wasted requests
- An event waits for the next poll → **up to 2s late**

## Long polling flow

The client asks once. The server holds the request open until there is news or 10s pass.

```text
t=0s   client asks (since=0)  → server holds the request...
t=7s                            server publishes event #1
t=7s   server replies         → client gets event #1    NEW (~0 ms late)
t=7s   client asks again (since=1) → server holds...
t=14s                           server publishes event #2
t=14s  server replies         → client gets event #2    NEW (~0 ms late)
```

If no event comes within **10s**, the server gives up and replies `204` (empty). The client simply asks again.

```text
t=0s   client asks (since=2)  → server holds...
t=10s  timeout                → server replies 204
t=10s  client asks again (since=2) → server holds...
```

- Request is open for up to **10s**, not 2s
- Almost no empty replies (only on timeout)
- Event arrives **right when it is published**

## Timings at a glance

- Event published every **7s** (`EVENT_EVERY_MS` in the server)
- Short poll interval **2s** (`SHORT_POLL_INTERVAL_MS` in the client)
- Long poll timeout **10s** (`LONG_POLL_TIMEOUT_MS` in the server)
- Client runs for **30s**, then prints a summary (`RUN_SECONDS` in the client)

## Files

- `PollingServer.java` → `/short` answers with the latest event. `/long?since=N` waits until an event newer than `N` exists (or 10s timeout, `204`)
- `PollingClient.java` → polls in `short` or `long` mode for 30s, prints each response and a summary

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

- Short polling sent **3× the requests**, 11 of them empty, and still saw events ~600 ms late
- Long polling sent 5 requests, 0 empty, events ~5 ms late

## How long polling works on the server

```java
synchronized (lock) {
    while (version <= since) {   // nothing newer than what the client has
        lock.wait(timeLeft);     // park this request thread, release the lock
    }
}
// publish() calls lock.notifyAll() -> every waiting request wakes and replies
```

- `version` = how many events the server has published so far
- `since` = the version the client has already seen (`lastVersion` in the client)
- `version <= since` → nothing new → request waits. `version > since` → reply right away
- Timeout (10s) returns `204`; client asks again. Keeps proxies and load balancers from killing idle requests
- Server uses a cached thread pool: the default single-thread executor would block every request behind one waiting long poll
- Only the **latest** event is kept, so if several events happen between polls the client sees just the newest

## Try

- Set `EVENT_EVERY_MS = 15000` in the server → long polls time out (`204`) before each event
- Set `SHORT_POLL_INTERVAL_MS = 200` in the client → lower delay, but far more empty requests
- Run several long-poll clients at once → one publish wakes all of them together
