# HLL-ai Project Analysis

## 项目用途

`HLL-ai` 是一个基于 Spring Boot 和 Spring AI 的后端项目，当前主要提供 AI 聊天能力：

- 普通聊天：通过 Ollama 本地模型响应用户问题。
- 游戏聊天：通过 OpenAI 兼容接口驱动特定角色扮演提示词。
- 智能客服：通过 OpenAI 兼容接口结合 Spring AI Tool Calling 查询课程、校区，并创建试听预约。
- 聊天记忆：通过自定义 `ChatMemoryRepository` 将会话消息保存到 Redis。
- RAG / PDF 能力：项目已引入 Spring AI PDF Reader、Embedding、VectorStore，并在测试中使用 `Lab01_Group1.pdf` 做 PDF 读取、向量写入和相似度检索实验；主业务接口里尚未形成完整 ChatPDF 上传/检索流程。

当前未发现正式 `README.md`、`docs` 目录、数据库初始化 SQL、`docker-compose` 文件或前端项目配置。

## 技术栈

- Java：17，来自 `pom.xml` 的 `java.version`。
- 构建工具：Maven Wrapper，`.mvn/wrapper/maven-wrapper.properties` 指向 Maven `3.9.16`。
- 后端框架：Spring Boot `4.0.6`。
- Web：`spring-boot-starter-webmvc`。
- AI：Spring AI `2.0.0-M7`。
- 模型接入：
  - Ollama：`http://localhost:11434`，聊天模型 `deepseek-r1:7b`。
  - OpenAI 兼容接口：`https://dashscope.aliyuncs.com/compatible-mode/v1`，聊天模型配置为 `qwen3.7-plus`，Embedding 模型 `text-embedding-v3`，维度 `1024`。
- 数据库访问：MyBatis-Plus `3.5.16`，MySQL Connector/J。
- Redis：Spring Data Redis，当前用于聊天记忆。
- 辅助：Lombok `1.18.42`。

## 后端模块

### 启动入口

- `src/main/java/com/atguigu/hllai/HllAiApplication.java`
  - Spring Boot 主类。
  - 使用 `@MapperScan("com.atguigu.hllai.mapper")` 扫描 MyBatis Mapper。

### 配置模块

- `config/CommonConfiguration.java`
  - 定义 `ChatMemory`，基于 Spring AI `MessageWindowChatMemory`。
  - 定义 `VectorStore`，当前使用 `SimpleVectorStore`，由 `OpenAiEmbeddingModel` 提供向量。
  - 定义三个 `ChatClient`：
    - `chatClient`：Ollama 模型，普通聊天。
    - `gameChatClient`：OpenAI 兼容模型，游戏聊天。
    - `serverChatClient`：OpenAI 兼容模型，智能客服，挂载 `CourseTools`。
- `config/MvcConfiguration.java`
  - 开放全局 CORS：允许所有来源、常见 HTTP 方法和所有请求头。

### Controller

- `controller/ChatController.java`
  - `GET/POST /ai/chat?prompt=...&chatId=...`
  - 流式返回普通聊天内容。
  - `GET /ai/history/{type}`
  - 查询 Redis 中的会话 ID 列表。
  - `GET /ai/history/{type}/{chatId}`
  - 查询指定会话的历史消息。
- `controller/GameController.java`
  - `/ai/game?prompt=...&chatId=...`
  - 流式返回游戏角色聊天内容。
- `controller/ServerController.java`
  - `/ai/service?prompt=...&chatId=...`
  - 流式返回客服聊天内容，可通过工具查询课程、校区和创建试听预约。

### Redis 聊天记忆

- `repository/RedisChatMemoryReposity.java`
  - 实现 Spring AI `ChatMemoryRepository`。
  - 会话 ID 集合 key：`hll-ai:chat-memory:conversation-ids`，使用 ZSet 存储并按时间排序。
  - 单个会话消息 key：`hll-ai:chat-memory:conversations:{conversationId}:messages`。
  - 消息以 JSON 字符串保存，结构由 `DTO/RedisChatMessage.java` 负责和 Spring AI `Message` 互转。

### 文件/RAG 雏形

- `repository/FileRepository.java`
  - 已定义接口：
    - `save(String chatId, Resource resource)`
    - `getFile(String chatId)`
  - 当前只看到接口，未发现实现类。
- `src/test/java/com/atguigu/hllai/HllAiApplicationTests.java`
  - 使用 `PagePdfDocumentReader` 读取 `Lab01_Group1.pdf`。
  - 使用 `SimpleVectorStore` 添加 PDF 文档并做相似度搜索。

### 业务工具和数据库访问

- `tools/CourseTools.java`
  - 暴露 Spring AI Tool：
    - 查询课程。
    - 查询校区。
    - 创建试听预约。
- `service/*`
  - `ICourseService`
  - `ISchoolService`
  - `ICourseReservationService`
  - 对应实现类均继承 MyBatis-Plus `ServiceImpl`。
- `mapper/*`
  - `CourseMapper`
  - `SchoolMapper`
  - `CourseReservationMapper`
  - 均继承 MyBatis-Plus `BaseMapper`。
- `entity/*`
  - `Course` -> 表 `course`
  - `School` -> 表 `school`
  - `CourseReservation` -> 表 `course_reservation`

## 前端模块

当前未发现独立前端模块：

- 未发现 `package.json`。
- 未发现 Vite、Vue、React、Next.js 等前端配置。
- 未发现静态页面目录或前端构建脚本。

因此当前项目应按后端 API 服务理解。若需要前端，需要另建前端项目或补充静态资源/API 调用页面。

## 数据库和中间件

### MySQL

配置来源：`src/main/resources/application.yaml`

- 地址：`127.0.0.1:3306`
- 数据库：`itheima`
- 用户名：`root`
- 密码：`123456`
- Driver：`com.mysql.cj.jdbc.Driver`

项目中未发现 SQL 初始化脚本。根据实体推测至少需要以下表：

- `course`
  - `id`
  - `course_name`
  - `edu`
  - `course_type`
  - `price`
  - `duration`
- `school`
  - `id`
  - `school_name`
  - `city`
- `course_reservation`
  - `id`
  - `course`
  - `student_name`
  - `contact_info`
  - `school`
  - `remark`

### Redis

配置来源：`src/main/resources/application.yaml`

- 地址：`39.104.85.194`
- 端口：`6379`
- database：`1`
- 密码：未配置。

当前 Redis 用途：

- 保存 Spring AI 聊天历史。
- 保存会话 ID 索引。

当前 `pom.xml` 中 Redis Vector Store 依赖处于注释状态，所以主应用尚未启用 Redis 向量数据库自动装配。

### Ollama

配置来源：`src/main/resources/application.yaml`

- 地址：`http://localhost:11434`
- 模型：`deepseek-r1:7b`

普通聊天 `chatClient` 依赖该服务。启动前需要本地 Ollama 已运行并已拉取该模型。

### OpenAI 兼容模型服务 / 阿里云 DashScope

配置来源：`src/main/resources/application.yaml`

- base-url：`https://dashscope.aliyuncs.com/compatible-mode/v1`
- api-key：`${OPENAI_API_KEY}`
- chat model：`qwen3.7-plus`
- embedding model：`text-embedding-v3`
- embedding dimensions：`1024`

账号密码来源：

- API Key 不在配置文件中明文保存。
- 需要通过环境变量 `OPENAI_API_KEY` 提供。

## 启动顺序

1. 准备 JDK 17。
2. 准备 Maven，或直接使用项目自带 Maven Wrapper：`mvnw.cmd`。
3. 启动 MySQL，并确保存在数据库 `itheima` 以及业务表。
4. 启动 Redis，或确认远程 Redis `39.104.85.194:6379` 可访问。
5. 启动 Ollama：
   - 确保 `http://localhost:11434` 可访问。
   - 确保模型 `deepseek-r1:7b` 已存在。
6. 设置环境变量：
   - `OPENAI_API_KEY`
7. 启动后端：
   - Windows：`.\mvnw.cmd spring-boot:run`
   - 或打包后运行：`.\mvnw.cmd package`，再运行生成的 jar。
8. 访问接口：
   - 普通聊天：`/ai/chat?prompt=你好&chatId=chat-1`
   - 游戏聊天：`/ai/game?prompt=...&chatId=chat-1`
   - 客服聊天：`/ai/service?prompt=...&chatId=chat-1`
   - 会话列表：`/ai/history/chat`
   - 会话消息：`/ai/history/chat/{chatId}`

## 潜在风险

- `application.yaml` 中 MySQL 账号密码为明文，且使用本地 `root/123456`，环境迁移时容易失败，也不适合生产。
- Redis 使用公网 IP `39.104.85.194:6379`，未看到密码、TLS 或连接池安全配置，存在安全和可用性风险。
- `OPENAI_API_KEY` 依赖环境变量，若未设置，OpenAI 兼容模型、Embedding 和相关测试会失败。
- `chatClient` 使用 Ollama，`gameChatClient` 和 `serverChatClient` 使用 OpenAI 兼容接口；本地启动时需要同时满足 Ollama 和 DashScope API Key，否则部分 Bean 初始化或调用可能失败。
- 当前向量库使用 `SimpleVectorStore`，属于内存级实现，应用重启后数据不会持久化，不适合正式 RAG 数据。
- Redis Vector Store 依赖和配置被注释，尚未真正接入 Redis 向量检索。
- `FileRepository` 只有接口没有实现，ChatPDF 的文件保存、chatId 与文件映射、按 chatId 获取文件能力尚未落地。
- 未发现数据库 SQL 初始化脚本，新环境无法直接创建 `course`、`school`、`course_reservation` 表。
- `src/main/resources/mapper/*.xml` 的 namespace 指向 `org.py.mymodule.submodule.mapper.*`，但主应用 Mapper 包是 `com.atguigu.hllai.mapper`，如果后续 XML 中加入自定义 SQL，可能无法绑定到当前 Mapper。
- `mymodule` 目录下存在另一套 `org.py.mymodule.submodule` 实体和服务接口，但未发现独立 `pom.xml` 或主项目引用，可能是代码生成残留或未集成模块。
- 多个源码文件中的中文注释和提示词呈现编码乱码，后续维护提示词、业务文案和测试断言时容易误判真实内容。
- 全局 CORS 允许 `*`，开发阶段方便，生产环境需要收紧来源。
- Controller 方法当前没有参数校验、用户鉴权和会话归属校验，接入真实用户后需要补齐权限隔离。
- 聊天历史以整段 JSON 覆盖写入 Redis String，长会话下可能出现大 value、并发覆盖和历史无限增长问题。
- `pom.xml` 使用 Spring Boot `4.0.6` 与 Spring AI `2.0.0-M7`，版本较新且 Spring AI 为里程碑版本，需要注意依赖兼容和 API 变化。
