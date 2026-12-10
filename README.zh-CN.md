# tianxuan-service

[English](README.md) | [中文](README.zh-CN.md)

`tianxuan-service` 由 `stellar-enclosure-archetype-web` 生成，是一个独立的、只负责组织领域的 Project。Adapter 实现本工程自有 Facade 模块发布的 Organization 契约，Infrastructure 消费对端工程发布的 Evaluation 契约。

## Maven Profiles 与外部启动参数

从 `dev`、`test` 和 `prod` 中选择一个环境 profile，Maven 默认使用 `dev`。
下方本地 `spring-boot:run` 命令通过 `ORGANIZATION_RABBIT_ENABLED=false` 关闭 RabbitMQ，适用于开发机无 Broker 的场景。
本地需要 RabbitMQ 投递时，使用 `-Drun.profile=dev,readwrite,outbox`，同时提供 PostgreSQL 主库与对应副本、Outbox schema 和 RabbitMQ 配置。
Surefire 使用 `test`。堆内存参数按部署资源调整。

在项目根目录执行，多模块项目先安装兄弟模块依赖：

```bash
mvn install
ORGANIZATION_RABBIT_ENABLED=false mvn -pl tianxuan-service-starter -Pdev spring-boot:run
mvn -Pprod -Drun.profile=prod,readwrite,outbox -Drun.jvm-args="-Xms1g -Xmx2g" \
  -Drun.server-port=8080 \
  -Drun.config-location=file:/etc/myapp/override.yml package
```

Maven 在 `process-resources` 阶段生成 `tianxuan-service-starter/target/launch.args`，打包时也会生成。
切换 profile 或 `-Drun.*` 参数后，无须 `clean` 即可更新文件。此执行仅使用 `@...@`
过滤 `src/main/launch/launch.args`，现有 YAML 占位符继续在运行时解析，参数文件不进入 JAR。

将可执行 JAR 与 `launch.args` 一起部署，JAR 可重命名为 `app.jar`，然后在部署目录执行：

```bash
java @launch.args -jar app.jar
java @launch.args -Xmx3g -jar app.jar --server.port=9080
```

文件记录 JVM 参数、Spring profile、端口及额外配置位置。这些显式系统属性优先于对应环境变量；
`-Drun.*` 覆盖 Maven 默认值，JVM 覆盖参数放在 `-jar` 前，Spring 命令行覆盖参数放在 JAR 后。
单独 `java -jar` 或 IDE 直接运行 main 不会自动读取该文件。相对配置路径以启动工作目录为准，
并非参数文件所在目录；部署建议使用绝对 `file:` 路径，Windows 路径使用正斜杠。
额外文件补充 `application.yml` 和选中的 `application-{profile}.yml`，不替换默认配置位置；
要求文件必须存在时去掉 `optional:`。密码和密钥继续通过现有环境变量/secrets 注入，不写入 `run.*`。

## 构建与验证

验证所有模块：

```bash
bash ./mvnw -V --no-transfer-progress clean verify
```

必须使用 `verify` 而非 `test`：架构治理插件绑定在该阶段，并以 `unknownLayerPolicy=FAIL`
运行，任何解析不到分层的模块或类都会让构建失败。

打包分层可执行 Jar：

```bash
bash ./mvnw -V --no-transfer-progress -DskipTests package
```

使用通过 `EGON_CONFIG_DECRYPT_KEY` 或 `EGON_CONFIG_DECRYPT_KEY_FILE` 提供的 32 字节密钥加密配置值：

```bash
printf '%s' 'plain-text' | EGON_CONFIG_DECRYPT_KEY='replace-with-32-byte-secret-key' \
  bash ./mvnw -q -pl tianxuan-service-starter -am -DskipTests compile exec:java \
  -Dexec.mainClass=top.egon.cola.platform.tianxuan.starter.config.encryption.ConfigCipherCli
```

`ConfigCipherCli` 不接受任何参数，明文从标准输入读取；`exec:java` 在 Maven 自身的 JVM 中运行，
上面的管道才能送达。将输出的 `ENC(v1:...)` 值填入配置。

## CQERS 架构

Application 保留已有 Manage 入口，将每个 Command、Query 和需要消费的业务 Event 委托给对应的
`XxxCmdExe`、`XxxQueryExe`、`XxxEventExe`，位置为 `application/<业务域>/executor/{command,query,event}`。
Query 保持只读；EventExe 处理收到的业务事件，出站事件通过 Domain 端口交给 Infrastructure 的
MQ/Outbox 实现发布。事务、校验、幂等与投递语义保持原有用例约束；SSE 流事件不是消息消费事件。
独立的 Components CRUD code generator 已支持 native Light、Web、Service 的 CQERS 执行器与
显式入站事件；Agent 和 Open 不在支持范围。旧版生成文件须审阅迁移，不能绕过所有权与冲突保护。

## 模块

```text
tianxuan-service-common
tianxuan-service-facade
tianxuan-service-domain
tianxuan-service-application
tianxuan-service-infrastructure
tianxuan-service-adapter
tianxuan-service-starter
```

## 领域优先结构

业务代码先按领域组织，再按技术职责组织：

```text
domain/user/entities
application/teaching/manage/impl
application/user/pojo/command
infrastructure/teaching/po
infrastructure/user/repo
adapter/teaching/pojo/dto
adapter/user/facade/impl
```

共享运行时能力保留在各自的层根包中。外部 Evaluation 边界位于 `infrastructure/client/evaluation`，这是有意保留的例外；领域侧只持有 `domain/teaching/service` 端口与值对象。

## 依赖图

```text
common         -> no generated module
domain         -> common
application    -> domain
infrastructure -> domain, 可选的 Evaluation Facade
adapter        -> application, canonical Organization Facade
starter        -> adapter, infrastructure
```

Domain 显式声明父 POM 管理的 Lombok，作用域为 `provided`，保证 code-gen POJO 可编译，不增加运行时依赖。

Infrastructure 实现 Domain 所有的端口。Adapter 不能直接访问 Infrastructure，Starter 只包含组装配置。两个 canonical Facade 都是独立 artifact，不依赖当前生成项目，因此 Web/Service Maven 依赖图不会形成循环。

持久化使用 Common MP Repository 与显式 Mapper XML；Domain Service 不依赖技术 CRUD 类型。

## 领域

完整的 `user` 垂直领域负责创建和查询用户、分配角色、授予权限、缓存用户读取结果，并发布已提交的变更。

完整的 `teaching` 垂直领域负责创建和查询成绩与学校班级、缓存查询结果，并发布已提交的变更。用户与班级的分配是一个同时使用两个 Domain repository 的 Application 事务；`school_class_users` 是权威的成员关系。

## 运行 Profile 与集成

`dev` 是本地工作站开发和 `feature/*` 分支验证的默认 profile，使用由环境变量提供的 PostgreSQL、Redis、外部 Tianshu 和 COLA RPC 集成。RabbitMQ 默认启用，使用 `dev,readwrite,outbox` profile 组合。

Maven 测试会自动选择 `test`，`dev`、`release/*` 和 `hotfix/*` 分支的测试流水线也使用该 profile。它使用 PostgreSQL 兼容模式的 H2、内存缓存/幂等 adapter、本地事件发布器、确定性的 Evaluation 查询 stub、已关闭的 RabbitMQ 与 外部 Tianshu 连接，以及已关闭的 COLA RPC provider/consumer 与 registry。

`prod` 仅用于 `main` 分支的运行时构建和部署。仅在提供可选对端坐标时，`dev` 与 `prod` 才使用 COLA RPC Evaluation Facade client，超时 3000 ms、重试次数为 0，并在启动时检查引用。每个被消费的 Facade 都有各自的 group 变量：`EVALUATION_COURSE_FACADE_GROUP`（默认 `course`）、`EVALUATION_EXAM_FACADE_GROUP`（默认 `exam`）、`EVALUATION_SCORE_FACADE_GROUP`（默认 `score`），版本号为 `EVALUATION_FACADE_SERVICE_VERSION`（默认 `1.0`）。


## 集成职责

- Adapter 负责 HTTP `/api/v1/**`、GraphQL `/graphql`、入站 RabbitMQ command、COLA RPC Facade export、请求校验、过滤器和协议转换。
- Infrastructure 负责 Common MyBatis-Plus 持久化、受管 PostgreSQL DDL、Redis adapter、出站 RabbitMQ event、Application 方法日志 AOP，以及可选的 Evaluation Facade 客户端适配器。
- Starter 负责 OpenAPI 组装、运行时 profile、Actuator、Prometheus、Jackson、异步执行和配置解密。
- Organization 契约由本工程自己的 Facade 模块发布。若生成时同时提供 `evaluation-facade.group-id`、`evaluation-facade.artifact-id`、`evaluation-facade.version` 与 `evaluation-facade.package` 四项，Evaluation 契约作为外部工件接入；若四项全部省略，则不生成对端依赖、客户端、领域服务和值对象及相关配置。

若选择生成，Evaluation 查询客户端是暂未使用的集成基础能力；当前没有 Application 用例调用它。

RabbitMQ command 使用总计三次尝试、有限退避和死信队列。出站领域事件在业务事务内入队，提交后由 Outbox 组件投递。

中央父 POM `stellar-enclosure-archetypes-parent` 定义 `stellar-enclosure.outbox.version`。Web 项目 POM 在依赖管理中为 Outbox Starter 选择该版本，由 Infrastructure 声明依赖。

## 错误契约

HTTP 失败使用包含 `code`、`message`、`traceId`、`timestamp` 和 `fieldErrors` 的稳定响应体。状态语义为：`400` 校验失败，`403` 禁止访问，`404` 资源不存在，`409` 冲突，`422` Domain 拒绝，`503` 必需依赖不可用，`500` 未预期失败。GraphQL 通过 error extensions 暴露相同字段；Facade 失败携带相同 code 和 trace ID。

## 原生 RPC 与 Tianshu

本工程发布自有 Facade 模块中的 Protobuf 契约所包含的 10 个 organization unary 操作。每个具名 `*FacadeImpl` 继续调用既有用例。可选的 Evaluation 查询使用受管 Service 地址、精确方法及对应 OAuth binding。

生产环境从不可变 `baseline.json` 冷启动，通过天枢内部 HTTP Service 拉取快照并发送回执。使用同时具备 `tianshu:config:read` 与 `tianshu:config:receipt:write` 的 SERVICE 注册，另外挂载 kubelet 投影的 Pod 绑定 token。

文档由 platform OpenAPI MVC starter 提供，现有业务 HTTP 访问保持。文档治理默认关闭；开启前须配置平台身份、发布分组、完整授柄SERVICE验证与 `yuheng.openapi.read` scope，并为已发布 handler 显式补齐 `@Operation(operationId = "...")`。Tianquan-Shoubing Servlet filter 自动注册关闭。

`test` 使用 H2 和本地替身，关闭 RPC provider/consumer 与天枢配置投递。生产由应用命名的 Redis Cluster 客户端承接缓存与发号租约。Spring Boot Config Data 加载后解密受保护配置。

## 星垣身份与授权

10个REST与10个GraphQL root均要求面向当前精确资源的已验证USER Token、对应tianxuan-service:<intent> delegation scope，以及独立的namespace RBAC资源/permission。业务与MP审计actor/tenant只来自可信主体，actor/role/tenant headers不授权；仅liveness/readiness公共。REST/GraphQL写入在用例前按实际提交字段检查当前role field rules，field定义cap本身不授WRITE。

10个native RPC方法要求已验证TENANT SERVICE身份、固定audience与本方法scope。共同SDK严格确认usage proof并在finally恢复callback tenant/actor/kind；facade metadata仅传递trace/幂等，不构造SYSTEM或伪USER。GraphQL使用immutable身份/scope/proof/trace和框架callback Adapter/Decorator，aliases共用一次已确认DENY marker；依赖/审计Unavailable不降为普通拒绝。

带可选 Evaluation Facade 的项目通过 `EVALUATION_RPC_NAMESPACE` 和 `EVALUATION_RPC_SERVICE` 绑定 Kubernetes 稳定 Service。传输和 OAuth binding 只允许 `CourseService/GetCourse`, `ExamService/GetExam`, `ScoreService/GetScore`，且绑定版本必须一致。省略 peer facade 时，两组调用绑定均为空。

运行配置需要明确HTTPS trusted issuer/JWK、严格撤销endpoint/epoch、独立control/tenant client凭据和独占audit spool/HMAC key。SDK Servlet自动注册关闭，由应用持有observation→IdP→RBAC→authorization→可信业务context链。内部 RPC 通过受管 Service 使用 h2c。高优先级文档窄链在治理启用时验证完整SERVICE与yuheng.openapi.read，关闭治理也不公开文档。目录登记不自动授权。external-off测试提供明确SDK事实，不代表数据库、Redis、Cilium 和浏览器现场验收。

## Repository、CQE 与 PostgreSQL

本脚手架使用 MyBatis-Plus 3.5.16：Domain Service 保留业务语义，具体 Repository 继承 `EgonColaRepository`，Mapper 继承 `EgonColaMapper`；查询全部使用显式 XML。PO 继承 `EgonModel` 的 id、tenantId、创建/更新用户与时间、`LocalDateTime deletedAt`、`Long version`。活动行是 NULL，软删写 UTC 时间戳并递增版本。AR/QueryChain 不启用，技术元数据强制填充；枚举与字段 handler 遵循 Common 契约。

`APP_DATASOURCE_MODE` 默认使用 `SHARDING`，事务类型为 LOCAL；启用 `readwrite` Spring profile 使用内置的 `SHARDING_READWRITE` 拓扑。单表使用明确的 `!SINGLE group.schema.table`；广播表只读。默认 legacy tenant 路由保持原地址。可选两级模板见 `src/test/resources/sharding/two-level-readwrite.yml`（多模块项目在 infrastructure 中）：先按 tenant_id 散列到 tenant slot，再按业务根 ID 散列到 bucket。订单与明细分别使用 id/order_id 共享同一根语义；同租户固定在一个物理组。该文件是仅含规则的示例，离线路由测试会校验它使用组件算法和 `DYNAMIC` 事务读；它不会作为应用配置自动加载，也未声明物理数据源或组件写入守卫，部署前须显式配置。

算法固定为 mix64-v1，T/B 是不超过 1024 的二次幂，乘积不超过 4096。库间均衡还依赖均衡 slot map 和租户负载；没有自动重分布。Query 缺次级键/范围查询受 fanout 上限约束，Command 必须有精确键。修改分布配置需配套新建表/迁移设计，不能直接套用测试模板到已有业务库。

Common MyBatis-Plus 组件统一管理数据源与拓扑，并提供受管 `EgonColaPostgreDdlRunner` bean。它按 `repository-manifest.json` 对明确指定的物理 PRIMARY schema 执行迁移，初始化空 schema，核对受管 schema 的 checksum、脚本前缀和路由指纹。非空且未纳管的 schema 报 `REBUILD_REQUIRED`。启动迁移默认关闭。应用截至 `V20261201_002` 的完整 manifest 时，同时启用 `readwrite,outbox` 并设置 `EGON_MP_AUTO_MIGRATE=true`。Runner 对每个物理主库执行 Outbox 和业务 manifest。启动流程随后验证路由表并等待副本回放 WAL。对齐迁移只将空的旧 `_0/_1` 分片表改名为 `_t0/_t1`，遇到有数据的分片表会失败。升级已有库前按下文核对路由指纹。`db/migration/sharding/**` 旧脚本作为档案保留。

读写分离使用 PostgreSQL 自身复制；启用 `readwrite` 后，普通业务查询（包括事务内查询）走 ROUND_ROBIN 副本，写入走对应主库。业务锁定读及强制主库 Hint 会被拒绝。副本延迟可能导致写后查询暂时读到旧数据；跨物理组写入会拒绝并标记回滚。不自动创建副本或故障选主。

启用 `readwrite` 时，除三个主库 URL 外，还需提供 `ORGANIZATION_SHARDING_MASTER_DATA_REPLICA_URL`、`ORGANIZATION_SHARDING_SHARD_0_REPLICA_URL` 和 `ORGANIZATION_SHARDING_SHARD_1_REPLICA_URL`。`ORGANIZATION_SHARDING_REPLICA_USERNAME` 和 `ORGANIZATION_SHARDING_REPLICA_PASSWORD` 可单独配置副本账号。每个副本地址需对应同组主库。既有库切换拓扑前应规划数据迁移并核验路由指纹。

启用 `organization.integrations.rabbit.enabled` 时，在 `readwrite` 后追加 `outbox` profile。直接启动可设置 `SPRING_PROFILES_ACTIVE=prod,readwrite,outbox`。使用 `launch.args` 时，在 Maven 打包阶段传入 `-Drun.profile=prod,readwrite,outbox`。首次启动前在三个主库预建空的 `egon_outbox` schema，并给迁移账号必要的 DDL 权限。受管 runner 在各主库先应用组件的 `db/egon-outbox-mp/manifest.json`，再执行对应业务 schema 迁移。组件消息表缺失时，业务版本 `V20261201_002` 会中止。使用 `EGON_MP_AUTO_MIGRATE=true` 执行向前迁移，并核对旧业务路由指纹对应移除四个技术路由后的相同 readwrite 拓扑。迁移完成后，临时关闭 RabbitMQ 仍需保留两个 profile，以维持数据库路由指纹有效。

业务事务内同步入队，组件随后送往已有 Exchange 和 RoutingKey，消息载荷延续既有契约。确认丢失可能导致重复投递。

受管进程按 `EGON_ID_REDIS_ENV` 与 `EGON_ID_REDIS_APP` 从 Redis Cluster 获取发号租约。各 profile 保持同一 MP 配置键；dev 才开启诊断，原始 recorder logger 为 OFF。动态表名默认关闭，只接受明确映射；MybatisBatch 在调用方事务中执行。

默认测试使用隔离 H2 和受控依赖。本工程不含 PostgreSQL 门控测试：`-Degon.pg.*` 与 `EGON_TEST_PG_*` 不被任何 POM、YAML 或测试读取，也没有测试启动或提供数据库。PG/SS 真实路由、迁移和性能 EXPLAIN 由使用者手动验收，没有失败不等于通过。

## 二级缓存

缓存仓储示例通过 `saveCached`、`updateCachedById` 和 `removeCachedById` 执行写入。组件缓存启用时，这些入口使用租户键调用配置的一致性策略；没有执行器时回退到普通 Spring 缓存失效。`saveCached` 要求提前分配正整数 ID。直接调用继承的 CRUD 方法会绕过这些缓存入口。缓存与 MyBatis 的租户 MDC 键须保持一致；副本延迟时，旧值仍可能在过期或下一次失效前重新进入缓存。

`application.yml`、`application-dev.yml`、`application-prod.yml` 均以 `egon.cola.component.cache.enabled=true` 交付；`test` 保留同样的键但设为 `enabled: false`，让单元与模块测试不依赖 Redis。`infrastructure/config/OrganizationRedisConfig.java` 已带 `@EnableCaching`，配置好 Redis 连接即可直接使用二级缓存。mp-sd-ext 基类已移除缓存端口耦合，具体
Repository 通过 `@CacheConfig`、`@Cacheable`、`@CacheEvict` 等注解声明策略；已有 Repository 示例使用 `findCachedById` /
`updateCachedById`（Agent 按业务自行声明）。普通 CRUD
不再隐式失效缓存，其他写入和删除入口也须声明失效。所有 profile 都声明同一组五个 TTL 键（`l1-expire`、`l1-jitter`、`l2-expire`、`l2-jitter`、`null-expire`）以及共享的 `key-prefix`、`tenant-mdc-key` 与批量/锁预算，只有取值随环境不同。Key、条件、组合操作、事务与同步加载限制详见 Stellar-Enclosure 仓库中的 `stellar-enclosure-component-common-cache-spring-boot-starter` 文档。

## Java 与 CQE 编码规范

普通实体使用 class，仅不可变值对象可用 record。普通构造目标使用 @Builder，包含父类字段的构建使用兼容继承链的 @SuperBuilder。持久化枚举使用 @EnumValue，前端 JSON 使用 @JsonValue。必须复用 Components 和 Common MP Repository。校验基于原生/自定义约束、@Valid、@Validated 与分组，ValidationUtils 仅作通用手工触发。软删除业务唯一键必须组合业务列与 deleted_at，并验证有效行 NULL 语义。Event 经 Egon 事务 Outbox 或实际 MQ 投递，明确事务、失败和消费幂等。现有代码及旧 SQL 应按新规范逐项复核；本文档更新不代表已经迁移。

## UTC 时间契约

四套 profile 均使用 ISO 字符串并声明 Jackson UTC；JVM 启动参数包含 `-Duser.timezone=UTC`，已有容器模板默认 `TZ=UTC` 并设置同一 JVM 参数。Agent 没有容器模板。业务展示时区由调用方决定。

时间线使用 `Instant`。Light/Service 的排课与考试 Command 遵循公共微秒契约；本模板不新增排课或考试功能。UTC 示例为 `2026-10-13T01:00:00.123456Z`。`LocalDate` 和 `LocalTime` 表示纯日期和墙钟时间，不做时区转换。既有 `LocalDateTime deletedAt` 仍为可空的 Legacy UTC token：NULL 表示活动，删除、version 和 tenant 规则保持兼容。

未部署的 Light/Service 初始化源仅将窗口列改为 `TIMESTAMP(6) WITH TIME ZONE`，既有 manifest 摘要与源字节一致；这不迁移已部署数据，也不修复已有 SQL 历史。排课唯一键既有差距不纳入本次范围。真实 PostgreSQL/JDBC 验收与离线/H2 测试分开。

## 容器交付

生成的项目使用一个从源码构建的 `deploy/container/Dockerfile`：

```bash
docker build --build-arg CONTAINER_ENGINE=docker -f deploy/container/Dockerfile -t tianxuan-service:local .
podman build --build-arg CONTAINER_ENGINE=podman -f deploy/container/Dockerfile -t tianxuan-service:local .
nerdctl build --build-arg CONTAINER_ENGINE=nerdctl -f deploy/container/Dockerfile -t tianxuan-service:local .
```

平台使用 [Kubernetes 交付输入](deploy/kubernetes/README.md) 部署已核验的 OCI 镜像摘要。PostgreSQL、Redis Cluster、RabbitMQ、Pod 身份和天枢配置由批准的发布输入提供。玉衡按应用授权范围发布公网入口。根目录 `Jenkinsfile` 负责测试和镜像构建，`PUBLISH_IMAGE=true` 时可发布镜像。

## 权限清单与受控交付

`permission-producer` profile 使用鉴神注解处理器导出 API 声明，聚合 FULL 清单并核验最终可执行制品。业务和应用标识应与前端一致，提交号及构建标识须使用真实值：

```sh
./mvnw -B -ntp -Ppermission-producer -Dpermission.business=example -Dpermission.application=example-app \
  -Dpermission.commit="$(git rev-parse HEAD)" -Dpermission.buildId=local-review clean verify
```

默认生产者清单和空目标配置不会授权在线操作。启用独立注册/激活工作流前，须配置固定 SDK、合同制品地址、已审核目标及受保护环境。注册产生候选版本，不授予角色，也不自动激活。生成 API 的资源 key 须属于配置的生产者前缀。现有 GraphQL 示例保留自身运行时授权，本 profile 不把它们导出为 HTTP 资源。

生成 CRUD 时，将 `apiContract.existingErrorMapper` 配置为 `top.egon.cola.platform.tianxuan.common.exception.GeneratedCrudErrorMapper`。
