# Throwaway Tor client for tools/tor-probe/probe.sh (ticket #13). No port is published.
FROM debian:trixie-slim
RUN apt-get update && apt-get install -y --no-install-recommends tor curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*
COPY probe.sh /probe.sh
ENTRYPOINT ["sh", "/probe.sh"]
