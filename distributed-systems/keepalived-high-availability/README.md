# Keepalived High Availability Prototype (Java)

Active-passive failover between two Java servers using Keepalived and a floating Virtual IP (VIP).
When the master dies, the backup claims the VIP within ~3s. Clients keep hitting the same IP.

## Architecture

<p align="center">
  <img src="architecture.svg" alt="Request flow: Mac to nginx to VIP to active keepalived node" width="680">
</p>

| Component | IP | Role |
|---|---|---|
| node1 | `192.168.100.10` | Keepalived MASTER, priority 100 + Java app |
| node2 | `192.168.100.20` | Keepalived BACKUP, priority 90 + Java app |
| VIP | `192.168.100.100` | Floats to whichever node is master |
| client | `192.168.100.50` | Nginx, proxies host `:8080` to VIP |

## Files

| File | Purpose |
|---|---|
| `App.java` | HTTP server (JDK `HttpServer`, no deps). `/` returns node id, `/health` returns status |
| `Dockerfile` | JDK 21 + keepalived, compiles `App.java` |
| `entrypoint.sh` | Starts keepalived in background, Java app in foreground |
| `keepalived-master.conf` / `keepalived-backup.conf` | VRRP config per node |
| `nginx.conf` | Client proxy that only knows the VIP |
| `docker-compose.yml` | 2 nodes + client on a fixed-subnet bridge network |
| `test-failover.sh` | Automated stop-master / restart-master check |

## Run

Prerequisites: Docker (or Podman) with Compose.

```bash
docker compose up --build
```

Check containers:

```bash
docker ps
```

Hit the VIP through nginx:

```bash
curl http://localhost:8080
curl http://localhost:8080/health
```

```json
{
  "node_id": "NODE-1",
  "node_type": "MASTER",
  "hostname": "node1",
  "timestamp": 1795960769981
}
```

`node_id` shows who currently holds the VIP. `node_type` is only the *starting* role from config. NODE-2 keeps saying `BACKUP` even after it takes over.

## Test Failover

Manual, with the monitor loop running in another terminal:

```bash
docker stop keepalived-master    # within ~3s responses switch to NODE-2 (backup)
docker start keepalived-master   # after a few seconds responses switch back to NODE-1 (preemption)
```

Automated:

```bash
./test-failover.sh
```
