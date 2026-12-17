#!/bin/bash
# 创业训练营知识平台 - 服务器一键部署脚本
# 在云服务器的"网页终端/VNC"里执行：
#   bash <(curl -fsSL https://raw.githubusercontent.com/yangzuozhi/Trading-knownledge/main/server-setup.sh)
# 或者先 git clone 仓库后：bash server-setup.sh

set -e
echo ""
echo "============================================================"
echo "  创业训练营知识平台 - 服务器一键部署"
echo "============================================================"
echo ""

# ---------- 1. 安装 Docker ----------
if ! command -v docker >/dev/null 2>&1; then
  echo "[1/5] 未检测到 Docker，正在安装..."
  curl -fsSL https://get.docker.com | sh
  systemctl start docker
  systemctl enable docker
  echo "      Docker 安装完成"
else
  echo "[1/5] Docker 已安装"
fi

# docker compose 插件
if ! docker compose version >/dev/null 2>&1; then
  echo "      正在安装 docker compose 插件..."
  mkdir -p /usr/local/lib/docker/cli-plugins
  curl -fsSL "https://github.com/docker/compose/releases/latest/download/docker-compose-$(uname -s)-$(uname -m)" \
    -o /usr/local/lib/docker/cli-plugins/docker-compose
  chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
fi
docker compose version

# ---------- 2. 获取代码 ----------
SRC_DIR=/root/cre-knowlege
if [ ! -f "$SRC_DIR/knownledge-local.zip" ]; then
  echo "[2/5] 正在从 GitHub 拉取部署包（约 57MB，请耐心）..."
  rm -rf /tmp/tk-clone
  git clone --depth 1 https://github.com/yangzuozhi/Trading-knownledge.git /tmp/tk-clone
  mkdir -p "$SRC_DIR"
  cp /tmp/tk-clone/knownledge-local.zip "$SRC_DIR/"
  cp /tmp/tk-clone/server-setup.sh "$SRC_DIR/" 2>/dev/null || true
  rm -rf /tmp/tk-clone
else
  echo "[2/5] 部署包已存在，跳过下载"
fi

# ---------- 3. 解压 ----------
APP_DIR=/root/knownledge
echo "[3/5] 解压到 $APP_DIR ..."
mkdir -p "$APP_DIR"
cd "$APP_DIR"
unzip -o "$SRC_DIR/knownledge-local.zip" >/dev/null 2>&1 || unzip -o "$SRC_DIR/knownledge-local.zip"
cd "$APP_DIR/knownledge-local"

# ---------- 4. 启动 ----------
echo "[4/5] 启动所有服务（首次需下载镜像，约几分钟）..."
docker compose up -d

# ---------- 5. 验证 ----------
echo "[5/5] 等待服务就绪（60 秒）..."
sleep 60
echo ""
echo "============================================================"
echo "  部署完成！"
echo ""
echo "  访问地址：  http://<服务器IPv6>:8080"
echo "  健康检查：  http://<服务器IPv6>:8080/healthz"
echo ""
echo "  演示账号（密码统一 Admin@2024）："
echo "    admin / coach01 / teacher01 / talent01 / traffic01"
echo ""
echo "  查看状态：  cd $APP_DIR/knownledge-local && docker compose ps"
echo "  查看日志：  docker compose logs -f"
echo "  停止服务：  docker compose down"
echo "============================================================"
echo ""

# 显示服务器 IP
echo "===== 本机 IP 地址 ====="
ip -6 addr 2>/dev/null | grep -E 'inet6' | grep -v '::1' | grep -v 'fe80' | awk '{print "  IPv6: "$2}'
ip -4 addr 2>/dev/null | grep -E 'inet ' | grep -v '127.0.0.1' | awk '{print "  IPv4: "$2}'
