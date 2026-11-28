# 智域 SmartBase

SmartBase 是面向内部文档查询的 RAG 知识库，支持大文件断点续传、异步解析入库、带权限的混合检索与多轮流式问答。

维护者：[李志豪（breeze25）](https://github.com/breeze25)

## 运行演示

用示例运维手册演示知识库 Agent 问答。截图来自本地运行的 SmartBase，模型接口使用本地模拟服务。

![知识库 Agent 回答发布流程，并标出引用文档和片段](docs/screenshots/knowledge-agent.png)

## 功能与实现

- **混合检索与权限过滤**：Elasticsearch 结合 KNN 召回、关键词匹配和 BM25 重排。检索时按文档归属、公开状态和组织标签过滤，文本降级继续使用权限条件。
- **分片上传与异步入库**：MinIO 保存并合并文件分片，Redis Bitmap 记录续传进度。Kafka 将上传与 Tika 解析、文本切分、向量化和索引写入解耦，处理失败可重试并进入死信主题。
- **流式问答与会话**：WebClient 接收模型流式响应，由 WebSocket 增量推送，再使用 Redis 管理最近的会话消息。
- **知识库 Agent**：提供独立问答接口，支持文本检索、文档查找与片段读取，并校验回答中的引用编号。

![知识库文档列表显示示例运维手册的上传状态和私有可见范围](docs/screenshots/knowledge-base.png)

## 技术栈

Java 17、Spring Boot 3、MySQL、Redis、Kafka、MinIO、Elasticsearch 8、Apache Tika、Spring Security、WebSocket、Vue 3、TypeScript。

## 本地运行

1. 将 `docs/.env.example` 复制为 `docs/.env`，填入本地密码和模型 API 密钥。JWT 密钥使用至少 32 字节随机值的 Base64 编码。先确认本机端口未被其他服务占用。
2. 在 `docs` 目录执行 `docker compose up -d` 启动依赖。首次启动 Elasticsearch 时需要下载 IK 插件。首次上传前，在 MinIO 控制台（`http://127.0.0.1:19001`）创建 `uploads` 存储桶。
3. 将 `docs/.env` 的同名变量载入当前终端环境，再从仓库根目录执行 `mvn spring-boot:run`。默认服务地址为 `http://localhost:8080`。
4. 进入 `frontend`，依次执行 `pnpm install` 与 `pnpm dev`，打开 `http://127.0.0.1:9527`。
5. 用启动时配置的管理员账号登录，或在登录页注册普通账号。管理员用户名默认是 `admin`，初次初始化时使用 `SMARTBASE_ADMIN_PASSWORD`。
