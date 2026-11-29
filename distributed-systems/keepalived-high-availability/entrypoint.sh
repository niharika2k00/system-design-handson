#!/bin/bash

# docker stop/start keeps the container filesystem, so an old PID file survives.
# keepalived would then see it, log "daemon is already running" and exit.
rm -f /run/keepalived*.pid

# process 1: Start keepalived in background
# -l: log to console  -n: don't fork (stay attached)  -D: detailed logs
/usr/sbin/keepalived -f /etc/keepalived/keepalived.conf -l -n -D &

# process 2: Start Java app in foreground (exec so it receives docker stop signals)
exec java -cp /app App
