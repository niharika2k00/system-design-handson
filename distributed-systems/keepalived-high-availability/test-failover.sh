#!/bin/bash

node_id() {
    curl -s --max-time 3 http://localhost:8080 | grep -o '"node_id": *"[^"]*"' | cut -d'"' -f4
}

echo "=== Keepalived Failover Test ==="
echo ""

echo "1. Testing initial state (should be NODE-1/MASTER):"
node_id
echo ""

echo "2. Stopping master node..."
docker stop keepalived-master
sleep 3
echo ""

echo "3. Testing after master stopped (should be NODE-2/BACKUP):"
for i in {1..3}; do
    node_id
    sleep 1
done
echo ""

echo "4. Restarting master node..."
docker start keepalived-master
sleep 4
echo ""

echo "5. Testing after master restarted (should be NODE-1/MASTER again):"
for i in {1..3}; do
    node_id
    sleep 1
done
echo ""

echo "=== Test Complete ==="
