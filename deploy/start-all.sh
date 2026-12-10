#!/bin/bash
# ============================================================
# 创业训练营平台 · 全量恢复（幂等，沙箱休眠后一键拉起）
# 用法: bash deploy/start-all.sh          # 恢复服务 + 公网隧道
#       NO_TUNNEL=1 bash deploy/start-all.sh  # 只恢复内网服务
# ============================================================
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JAR="$ROOT/campus-server/target/campus-server-1.0.0.jar"
BACKEND_PORT=8090
NGINX_PORT=8080
URL_FILE=/tmp/tunnel-url.txt

wait_port() { # $1=端口 $2=最大秒数
  local i=0
  while [ $i -lt "${2:-60}" ]; do
    ss -tln 2>/dev/null | grep -q ":$1 " && return 0
    sleep 1; i=$((i+1))
  done
  return 1
}

echo "==> 1/5 Docker 守护进程"
if ! docker info >/dev/null 2>&1; then
  (dockerd > /tmp/dockerd.log 2>&1 &)
  for i in $(seq 1 30); do docker info >/dev/null 2>&1 && break; sleep 2; done
fi
docker info >/dev/null 2>&1 && echo "    dockerd: OK" || { echo "    dockerd: FAILED"; exit 1; }

echo "==> 2/5 中间件容器 (mysql/redis/rabbitmq/minio)"
docker start campus-mysql campus-redis campus-rabbitmq campus-minio >/dev/null 2>&1 \
  || docker compose -f "$ROOT/deploy/docker-compose.yml" up -d mysql redis rabbitmq minio
sleep 4
docker ps --format "    {{.Names}} {{.Status}}" | grep campus || echo "    容器异常"

echo "==> 3/5 后端 (:$BACKEND_PORT)"
if ! ss -tln 2>/dev/null | grep -q ":$BACKEND_PORT "; then
  ( cd "$ROOT" && setsid nohup java -Xms256m -Xmx768m -jar "$JAR" --server.port=$BACKEND_PORT \
      > /tmp/campus-server.log 2>&1 < /dev/null & )
fi
wait_port $BACKEND_PORT 90 && echo "    后端: OK" || { echo "    后端: FAILED"; tail -20 /tmp/campus-server.log; exit 1; }
# 冒烟：登录接口必须可用（Redis/MySQL 就绪的判据）
CODE=$(curl -s -o /dev/null -w "%{http_code}" -X POST http://localhost:$BACKEND_PORT/api/auth/login \
  -H 'Content-Type: application/json' -d '{"username":"admin","password":"Admin@2024"}')
echo "    登录接口: HTTP $CODE"

echo "==> 4/5 Nginx (:$NGINX_PORT)"
nginx -t 2>/dev/null || { echo "    nginx 配置错误"; exit 1; }
nginx 2>/dev/null || nginx -s reload 2>/dev/null
wait_port $NGINX_PORT 10 && echo "    nginx: OK" || echo "    nginx: FAILED"

if [ -n "$NO_TUNNEL" ]; then
  echo "==> 5/5 跳过公网隧道 (NO_TUNNEL=1)"; exit 0
fi

echo "==> 5/5 公网隧道"
if pgrep -f "tunnel-daemon.sh" >/dev/null || pgrep -f "cloudflared tunnel" >/dev/null; then
  echo "    隧道已在运行: $(cat $URL_FILE 2>/dev/null)"
else
  rm -f /tmp/cf-out.log "$URL_FILE"
  setsid nohup "$ROOT/deploy/tunnel-daemon.sh" > /tmp/tunnel-daemon.log 2>&1 < /dev/null &
  for i in $(seq 1 30); do [ -s "$URL_FILE" ] && break; sleep 2; done
  URL=$(cat "$URL_FILE" 2>/dev/null)
  if [ -z "$URL" ]; then echo "    隧道: 未取到地址，见 /tmp/cf-out.log"; exit 1; fi
  # 公网自检（Cloudflare DNS 可能仅返回 IPv6，强制 IPv4；冷启动首包慢，最多 3 次）
  PC=""
  for i in 1 2 3; do
    PC=$(curl -s -4 -o /dev/null -w "%{http_code}" --connect-timeout 8 --max-time 20 "$URL/" 2>/dev/null)
    [ "$PC" = "200" ] && break; sleep 3
  done
  echo "    公网自检: HTTP ${PC:-timeout}"
  echo
  echo "============ 公网地址 ============"
  echo "  管理端  $URL/"
  echo "  学员端  $URL/learn/"
  echo "================================="
fi

# 自愈守护：周期性健康检查，掉线自动拉起（含隧道重连）
if pgrep -f "deploy/guard.sh" >/dev/null; then
  echo "    守护: 已在运行"
else
  setsid nohup bash "$ROOT/deploy/guard.sh" > /tmp/guard.log 2>&1 < /dev/null &
  echo "    守护: 已启动（间隔 ${INTERVAL:-60}s，日志 /tmp/guard.log）"
fi
