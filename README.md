# 智域 SmartBase

SmartBase 是面向内部文档查询的 RAG 知识库，支持大文件断点续传、异步解析入库、带权限的混合检索与多轮流式问答。

维护者：[李志豪（breeze25）](https://github.com/breeze25)

## 功能与实现

- **混合检索与权限过滤**：Elasticsearch 结合 KNN 召回、关键词匹配和 BM25 重排。检索时按文档归属、公开状态和组织标签过滤，文本降级继续使用权限条件。
- **分片上传与异步入库**：MinIO 保存并合并文件分片，Redis Bitmap 记录续传进度。Kafka 将上传与 Tika 解析、文本切分、向量化和索引写入解耦，处理失败可重试并进入死信主题。
- **流式问答与会话**：WebClient 接收模型流式响应，由 WebSocket 增量推送，再使用 Redis 管理最近的会话消息。
- **知识库 Agent**：提供独立问答接口，支持文本检索、文档查找与片段读取，并校验回答中的引用编号。

## 技术栈

Java 17、Spring Boot 3、MySQL、Redis、Kafka、MinIO、Elasticsearch 8、Apache Tika、Spring Security、WebSocket、Vue 3、TypeScript。

## 本地运行

1. 将 `docs/.env.example` 复制为 `docs/.env`，填入本地密码和模型 API 密钥。JWT 密钥使用至少 32 字节随机值的 Base64 编码。先确认本机端口未被其他服务占用。
2. 在 `docs` 目录执行 `docker compose up -d` 启动依赖。首次启动 Elasticsearch 时需要下载 IK 插件。
3. 将 `docs/.env` 的同名变量载入当前终端环境，再从仓库根目录执行 `mvn spring-boot:run`。默认服务地址为 `http://localhost:8080`。
4. 进入 `frontend`，依次执行 `pnpm install` 与 `pnpm dev`，打开 `http://127.0.0.1:9527`。

## 来源与许可

保留 PaiSmart 原项目许可和贡献署名。详见 [ATTRIBUTION.md](ATTRIBUTION.md) 和 [LICENSE](LICENSE)。
