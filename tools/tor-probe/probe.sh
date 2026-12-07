#!/bin/sh
# Probe the crypto sources of spec #12 through a real Tor exit (ticket #13).
# Runs inside the image built from this folder's Dockerfile:
#   docker --context dev build --label workflow.project=wallet-tracker -t wallet-tracker-tor-probe tools/tor-probe
#   docker --context dev run --rm --label workflow.project=wallet-tracker -v <outdir>:/out wallet-tracker-tor-probe [tries]
# Writes /out/results.tsv (source, try, http code, seconds, challenge/429) and /out/<source>-<try>.json bodies.
# Each request uses its own SOCKS username, so Tor gives it its own circuit.
# Addresses are well-known public ones: Bitcoin genesis, Ethereum Foundation, a Binance Solana wallet.
TRIES=${1:-3}
OUT=/out
mkdir -p "$OUT"

BTC=1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa
ETH=0xde0B295669a9FD93d5F28D9Ec85E40f4cb697BAe
SOL=9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM
MEMPOOL=http://mempoolhqx4isw62xs7abwphsq7ldayuidyx2v2oethdhhj6mlo2r6ad.onion
BSTREAM=http://explorerzydxu5ecjrkwceayqybizmpjjznk5izmitf2modhcusuqlid.onion
TOKENKEG=TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA

tor --SocksPort 9050 --Log "notice file /tmp/tor.log" --RunAsDaemon 1 --DataDirectory /tmp/tor
i=0
until grep -q "Bootstrapped 100%" /tmp/tor.log 2>/dev/null; do
  i=$((i+1)); [ $i -gt 180 ] && { echo "tor did not bootstrap"; tail /tmp/tor.log; exit 1; }
  sleep 1
done
echo "tor ready"

printf 'source\ttry\tcode\tseconds\tflag\n' > "$OUT/results.tsv"

# probe <name> <try> <url> [json body for POST]
probe() {
  name=$1; try=$2; url=$3; body=$4
  f="$OUT/$name-$try.json"
  if [ -n "$body" ]; then
    r=$(curl -s -o "$f" -w '%{http_code} %{time_total}' --max-time 60 \
      --socks5-hostname "probe-$name-$try:x@127.0.0.1:9050" \
      -H 'Content-Type: application/json' -d "$body" "$url")
  else
    r=$(curl -s -o "$f" -w '%{http_code} %{time_total}' --max-time 60 \
      --socks5-hostname "probe-$name-$try:x@127.0.0.1:9050" "$url")
  fi
  code=${r% *}; secs=${r#* }
  flag=-
  [ "$code" = 429 ] && flag=429
  grep -qiE 'cf-challenge|challenge-platform|Just a moment|cf_chl' "$f" 2>/dev/null && flag=cloudflare-challenge
  printf '%s\t%s\t%s\t%s\t%s\n' "$name" "$try" "$code" "$secs" "$flag" | tee -a "$OUT/results.tsv"
}

rpc() { printf '{"jsonrpc":"2.0","id":1,"method":"%s","params":%s}' "$1" "$2"; }

t=1
while [ $t -le "$TRIES" ]; do
  probe btc-mempool-onion $t "$MEMPOOL/api/address/$BTC"
  probe btc-blockstream-onion $t "$BSTREAM/api/address/$BTC"
  probe eth-blockscout-address $t "https://eth.blockscout.com/api/v2/addresses/$ETH"
  probe eth-blockscout-tokens $t "https://eth.blockscout.com/api/v2/addresses/$ETH/token-balances"
  probe eth-publicnode-balance $t https://ethereum-rpc.publicnode.com "$(rpc eth_getBalance "[\"$ETH\",\"latest\"]")"
  # balanceOf(ETH) on USDC
  probe eth-publicnode-usdc $t https://ethereum-rpc.publicnode.com \
    "$(rpc eth_call "[{\"to\":\"0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48\",\"data\":\"0x70a08231000000000000000000000000de0b295669a9fd93d5f28d9ec85e40f4cb697bae\"},\"latest\"]")"
  probe sol-mainnet-balance $t https://api.mainnet-beta.solana.com "$(rpc getBalance "[\"$SOL\"]")"
  probe sol-mainnet-tokens $t https://api.mainnet-beta.solana.com \
    "$(rpc getTokenAccountsByOwner "[\"$SOL\",{\"programId\":\"$TOKENKEG\"},{\"encoding\":\"jsonParsed\"}]")"
  probe sol-publicnode-balance $t https://solana-rpc.publicnode.com "$(rpc getBalance "[\"$SOL\"]")"
  probe sol-publicnode-tokens $t https://solana-rpc.publicnode.com \
    "$(rpc getTokenAccountsByOwner "[\"$SOL\",{\"programId\":\"$TOKENKEG\"},{\"encoding\":\"jsonParsed\"}]")"
  # Swap candidates (Blockstream answers 429 "get an API key"; publicnode refuses token queries without a token)
  probe btc-mempool-clearnet $t "https://mempool.space/api/address/$BTC"
  probe btc-emzy $t "https://mempool.emzy.de/api/address/$BTC"
  probe sol-drpc-balance $t https://solana.drpc.org "$(rpc getBalance "[\"$SOL\"]")"
  probe sol-drpc-tokens $t https://solana.drpc.org \
    "$(rpc getTokenAccountsByOwner "[\"$SOL\",{\"programId\":\"$TOKENKEG\"},{\"encoding\":\"jsonParsed\"}]")"
  probe price-kraken $t "https://api.kraken.com/0/public/Ticker?pair=XBTEUR,ETHEUR,SOLEUR,XMREUR,LINKEUR,USDCEUR,USDTEUR"
  probe price-coingecko $t "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum,solana,monero&vs_currencies=eur"
  t=$((t+1))
done
echo done
