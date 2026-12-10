#!/bin/bash
# ============================================================
# 平台自愈守护：周期性健康检查，服务掉线自动拉起
# 用法: setsid nohup deploy/guard.sh > /tmp/guard.log 2>&1 < /dev/null &
#       bash deploy/guard.sh --once     # 单次检查（可用于 cron / 手动）
# 检查项: docker 守护 / 4 个容器 / 后端 8090 / nginx 8080 / 隧道
# 说明: 沙箱休眠会杀掉全部进程（容器 Exited 255），唤醒后本脚本若存活即可自愈；
#       若本脚本也被杀，需外部触发（见 README / 手动 bash deploy/start-all.sh）。
# ============================================================
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
INTERVAL=${INTERVAL:-60}          # 检查间隔（秒）
LOG_LIMIT=2000                    # 日志最大行数，超出自动截断

log() { echo "$(date '+%F %T') $*"; }

healthy() {
  docker info >/dev/null 2>&1 || return 1
  for c in campus-mysql campus-redis campus-rabbitmq campus-minio; do
    [ "$(docker inspect -f '{{.State.Running}}' "$c" 2>/dev/null)" = "true" ] || return 1
  done
  pgrep -f "campus-server-1\.0\.0\.jar" >/dev/null || return 1
  curl -s -o /dev/null --max-time 4 http://127.0.0.1:8090/api/auth/login -X POST \
       -H 'Content-Type: application/json' -d '{}' || return 1
  curl -s -o /dev/null --max-time 4 http://127.0.0.1:8080/ || return 1
  pgrep -f "cloudflared [t]unnel" >/dev/null || return 1
  return 0
}

check_once() {
  if healthy; then
    log "health: OK"
    return 0
  fi
  log "health: DEGRADED → 执行恢复"
  bash "$ROOT/deploy/start-all.sh" >> /tmp/guard-recover.log 2>&1
  if healthy; then
    log "health: RECOVERED  url=$(cat /tmp/tunnel-url.txt 2>/dev/null)"
  else
    log "health: STILL BAD（详见 /tmp/guard-recover.log）"
  fi
}

if [ "$1" = "--once" ]; then
  check_once
  exit 0
fi

log "guard 启动，间隔 ${INTERVAL}s"
while true; do
  check_once
  # 日志瘦身
  if [ "$(wc -l < /tmp/guard.log 2>/dev/null || echo 0)" -gt $LOG_LIMIT ]; then
    tail -n 500 /tmp/guard.log > /tmp/guard.log.tmp && mv /tmp/guard.log.tmp /tmp/guard.log
  fi
  sleep "$INTERVAL"
done
