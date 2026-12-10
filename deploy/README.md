# 部署与演示指南

## 一、架构总览

```
浏览器（本机 hosts 映射虚拟域名）
   │
   ├── http://admin.campus.local   管理端（管理员/审核专家）
   ├── http://teach.campus.local   教学端（教练团/讲师团）
   └── http://learn.campus.local   学员端（人才团/流量团/决策团）
                │ Nginx :80（静态托管 dist + /api 反代）
                ▼
        Spring Boot :8080（fat jar，9 大模块）
                │
   ┌────────┬─────────┬─────────┬──────────┐
   ▼        ▼         ▼         ▼          ▼
 MySQL8   Redis7   RabbitMQ3   MinIO    智能体服务(可选)
 :3306    :6379    :5672      :9000/9001  Celery:5678
(容器)    (容器)    (容器)      (容器)
```

## 二、一键启动

```bash
bash deploy/start-all.sh
```

脚本会依次：拉起 4 个中间件容器 → 启动 Spring Boot → 启动 Nginx → 健康检查。

## 三、首次部署步骤（从零开始）

1. **中间件**：`docker compose -f deploy/docker-compose.yml up -d mysql redis rabbitmq minio`
2. **数据库**：
   ```bash
   docker exec -i campus-mysql mysql -uroot -proot123 --default-character-set=utf8mb4 < docs/sql/schema.sql
   docker exec -i campus-mysql mysql -uroot -proot123 --default-character-set=utf8mb4 < docs/sql/demo-seed.sql
   # 业务账号（后端连接用）
   docker exec campus-mysql mysql -uroot -proot123 -e "
     CREATE USER IF NOT EXISTS 'campus'@'%' IDENTIFIED WITH mysql_native_password BY 'campus123';
     GRANT ALL PRIVILEGES ON campus.* TO 'campus'@'%'; FLUSH PRIVILEGES;"
   ```
3. **后端打包启动**：
   ```bash
   cd campus-server && mvn -o package -DskipTests
   nohup java -jar target/campus-server-1.0.0.jar > /tmp/campus-server.log 2>&1 &
   ```
4. **前端构建**（产物已就绪可跳过）：
   ```bash
   cd campus-web/admin-web && pnpm install && pnpm build   # 产物 dist/
   ```
5. **Nginx**：
   ```bash
   cp deploy/nginx/campus.conf /etc/nginx/conf.d/campus.conf
   rm -f /etc/nginx/sites-enabled/default
   echo '127.0.0.1 admin.campus.local teach.campus.local learn.campus.local campus.local' >> /etc/hosts
   nginx -t && nginx
   ```

## 四、演示账号（密码统一 `Admin@2024`）

| 账号 | 姓名 | 角色 | 演示看点 |
|------|------|------|----------|
| admin | 平台管理员 | admin | 数据看板、用户管理、教材发布 |
| auditor | 李审核 | auditor | 审核工作台（待审3/审中2/驳回2 全状态） |
| coach01 | 王教练 | coach（兼讲师副角色） | 积分月榜第1（110分）、闯关路径 |
| teacher01 | 张讲师 | teacher（兼教练副角色） | 一人多岗 |
| talent01 | 刘同学 | talent | 学习记录、考试 60 分压线及格案例 |
| traffic01 | 陈运营 | traffic | 流量团素材、录播课 |
| decision01 | 赵决策 | decision | 决策团视角 |

## 五、演示数据分布

- 素材 14 条：覆盖 PENDING(3) / AUDITING(2) / PASSED(7) / REJECTED(2) 全状态机
- 教材 8 门：六维属性 道法术器势心 均有覆盖，6 上线 2 草稿
- 审核流水 10 条：含驳回理由、领取动作，可展示全量留痕
- 学习记录 11 条 / 考试成绩 6 条（通过率 83.3%）/ 积分流水 13 条（Redis 月榜自动重建）
- 录播课 5 节：3 就绪 / 1 转码中 / 1 待处理；数字人形象 3 套
- 智能体任务 4 条：WAIT_CONFIRM×2（可现场演示人工确认流）

## 七、公网远程演示（Cloudflare 隧道）

国内**家庭/移动网络**直连 `trycloudflare.com` 会被 DNS 污染（ERR_NAME_NOT_RESOLVED），**公司网络一般可达**。演示请用公司网络。

```bash
# 1) 确认本地服务（一键拉起）
bash deploy/start-all.sh

# 2) 启动隧道守护（掉线自动重连，地址写入 /tmp/tunnel-url.txt）
nohup deploy/tunnel-daemon.sh > /tmp/tunnel-daemon.log 2>&1 &

# 3) 查看当前公网地址
cat /tmp/tunnel-url.txt
```

- 免费隧道地址**每次重启会变**，演示前重新 `cat /tmp/tunnel-url.txt`
- 首屏加载约 15-20 秒（隧道限速 + gzip 传输），静态资源有 30 天浏览器缓存，二次访问秒开
- 需要固定域名/不限速：注册 Cloudflare（免费）绑定自有域名，或部署到自有云服务器

## 八、常见问题

| 现象 | 原因与处理 |
|------|-----------|
| 域名打不开 | 检查 `/etc/hosts` 是否有 `127.0.0.1 admin.campus.local ...`；`nginx -t` 后 reload |
| 登录 5001 | 后端日志 `/tmp/campus-server.log`；多为 MySQL 未启动或 campus 账号未创建 |
| 中文乱码 | 确认库表均为 utf8mb4：`SELECT table_collation FROM information_schema.tables WHERE table_schema='campus';` |
| 看板积分为空 | Redis 榜缺失会自动从 point_record 重建，也可手动触发：重启后端即可 |
| 上传失败 | MinIO 未启动或 bucket `campus-materials` 不存在；`docker start campus-minio` |
