#!/bin/bash
# Cloudflare 免费隧道守护：掉线自动重建，最新地址写入 /tmp/tunnel-url.txt
# 用法: nohup deploy/tunnel-daemon.sh > /tmp/tunnel-daemon.log 2>&1 &
URL_FILE=/tmp/tunnel-url.txt
OUT_LOG=/tmp/cf-out.log
while true; do
  rm -f "$OUT_LOG"
  cloudflared tunnel --url http://localhost:8080 --no-autoupdate > "$OUT_LOG" 2>&1 &
  CFPID=$!
  # cloudflared 运行期间轮询日志抓取 URL
  while kill -0 $CFPID 2>/dev/null; do
    URL=$(grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' "$OUT_LOG" 2>/dev/null | head -1)
    [ -n "$URL" ] && echo "$URL" > "$URL_FILE"
    sleep 5
  done
  echo "$(date '+%F %T') tunnel exited, reconnecting in 10s..."
  sleep 10
done
