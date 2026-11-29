# keepalived runs in linux
FROM eclipse-temurin:21-jdk-jammy

# keepalived: VRRP daemon that moves the VIP
# iproute2: `ip addr` to inspect which node holds the VIP
# tcpdump: watch VRRP adverts (IP protocol 112)
RUN apt-get update && \
    apt-get install -y keepalived iputils-ping iproute2 tcpdump && \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Compile at build time so containers start fast
COPY App.java .
RUN javac App.java

COPY entrypoint.sh /entrypoint.sh
RUN chmod +x /entrypoint.sh

EXPOSE 5000

ENTRYPOINT ["/entrypoint.sh"]
