# Changelog

本文件记录 IkuaiRouter-SDK 的版本变更。

格式遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，
版本号遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

> 本文件自 3.5.5 起开始维护，更早版本请查阅 git log。

---

## [3.5.8] - 2026-12-31

### Fixed

- 修复 iKuai 3.7.21 的 WAN 接口快照和 DHCP 服务端列表因未知字段导致解析失败的问题。新增 `InterfaceWan` 的 8 个字段和 `DHCPServer` 的 18 个字段，保留原有构造函数及访问器。
- 补齐响应实体的类级未知属性兼容标记。旧固件未返回的新属性保留为 `null`，序列化时只省略值为 `null` 的新增属性。保留原有响应节点和类型检查。

## [3.5.7] - 2026-09-25

### Fixed

- **后端创建的端口映射条目「允许的来源IP」出现 `userdata:` 值，导致 iKuai 拒绝所有来源IP、端口映射完全失效**（`NetMapping.src_addr`）。iKuai 的约定是「无来源限制 = 提交空字符串」（iKuai 网页编辑条目实测提交 `"src_addr":""`，其 dnat show 返回的全部条目 src_addr 也均为空串）。SDK 调用方从不设置 `src_addr`，字段为 null，Jackson 默认序列化让 add/edit 请求携带 `"src_addr":null`；iKuai 服务端对 null 走了未测试路径，将其初始化为 `"userdata:"` —— 用户自定义地址对象引用语法，名字为空即引用一个不存在的空对象，匹配不到任何来源IP
  - 修法：`src_addr` 字段默认值改为 `""`，与网页行为完全一致。一处修复覆盖 `addNetMapping` / `editNetMapping` / `findAndAddNetMapping`（单/多接口）全部写入路径，调用方零改动；反序列化时服务器返回值照常覆盖，不受影响
- **`lan_addr_int` 提交 0 而非真实换算值**（同类隐患一并修）：iKuai 网页总是提交真实换算值（实测 `lan_addr=10.1.107.26` → `lan_addr_int=167865114`，标准 IP 大端换算），而 SDK 调用方历来只设置 `lan_addr` 字符串、`lan_addr_int` 保持默认 0 提交。iKuai 目前容忍 0，但格式不一致随时可能变成下一个 `src_addr`
  - 修法：`setLan_addr` 内自动经 `IpAddrUtil.parseIpFromStringToLong` 同步计算。解析失败（非纯IP/null）宽容降级保持 0，不改变 setter 不抛受检异常的契约；反序列化路径不受影响（`setLan_addr_int` 再以服务器原始值覆盖）

---

## [3.5.6] - 2026-08-25

### Fixed

- **`parseUsedPorts` 对 `inter_face` 表示「绑定全部外网接口」的三种取值均正确处理**。iKuai 端口映射条目的 `inter_face` 为空或 `"all"` 时表示绑定全部外网接口，原先 `parseUsedPorts` 未识别该语义，导致条目被跳过、其占用端口不计入结果，上层据此返回一个实际已被占用的端口，造成端口重复配置。三种取值的来源与原先行为各不相同：
  - **`"all"`**（**最常发生的实际场景**）—— iKuai 面板选「任意」时 API 返回的字面字符串（已实测确认）。原先因 `"all".split(",")` 返回 `["all"]` 与任何真实接口名无交集而被跳过
  - **空串 / 纯空白** —— `"".split(",")` 返回 `[""]` 同样无交集而被跳过，因不报错而难以发现
  - **`null`** —— 第三方调用者或序列化缺失时可能出现，原先直接对 null 调 `split` 抛 NullPointerException，整个查找端口的调用链崩溃
  - 修法：`null || isBlank() || "all".equalsIgnoreCase(trim())` 三者一视同仁，均无条件视为匹配、把该条目的端口全部计入占用。一处修复覆盖四个公开方法（均走 `parseUsedPorts`）：`isWanPortInUse` / `isWanPortInUseMultiInterface` / `findAvailableNetMappingWanPort` / `findAvailableNetMappingWanPortMultiInterface`，后两者又被 `findAndAddNetMapping` / `findAndAddNetMappingMultiInterface` 复用
- **`getNetMappingByInterfaceAndWanPort` 的 null NPE 加固**：对 `inter_face` 为 null 做空文本归一后比较，不再抛 NullPointerException。此处是精确匹配语义（非交集判定），故 null 与传入空串相等、与任何真实接口名不相等。`downNetMappingByInterfaceAndWanport` 与 `delNetMappingByInterfaceAndWanport` 均委托该方法，一并覆盖
- **四个 `down*` 方法条目不存在时不再 NPE，与 `del*` 系列对齐为幂等语义**：`downNetMappingByInterfaceAndWanport` / `downDHCPStaticByMac` / `downDHCPStaticByIpAddr` / `downQosLimitByIpAddr` 原先均未对查询结果判空即取 `getId()`，条目不存在时抛 NullPointerException。现改为判空后返回 `true`（目标是「让该条目处于下线状态」，条目本就不存在即视为目标已达成）。此前 `del*` 系列已是此写法，`down*` 系列漏写，本次补齐

---

## [3.5.5] - 2026-06-19

本版本包含两部分工作：一是对 SDK 进行全面的稳定性、性能与代码质量重构（原 3.5.4.dev.01 ~ dev.06 六个阶段）；二是新增 OpenVPN 与认证计费用户 API 支持。

### Added

- **认证计费用户管理（pppuser）**
  - 新增 `PPPUser` 实体类（30 字段），含 `EnabledType`、`PPPType` 常量
  - `IkuaiRouter` 新增 8 个方法：`getPPPUserList`、`getAllPPPUserList(pageSize)`、`getPPPUserById`、`getPPPUserByUsername`、`addPPPUser`、`editPPPUser`、`downPPPUserById`、`delPPPUserById`
- **认证在线用户查询（ppp_online）**
  - 新增 `PPPOnline` 实体类
  - `IkuaiRouter` 新增 `getPPPOnlineList()`
- **计费套餐管理（ppp_package）**
  - 新增 `PPPPackage` 实体类
  - `IkuaiRouter` 新增 4 个方法：`getPPPPackageList`、`addPPPPackage`、`editPPPPackage`、`delPPPPackageById`
- **OpenVPN 服务端（openvpn-server）**
  - 新增 `OpenVPNServer` 实体类（`status` 字段：0=关闭，1=开启）
  - `IkuaiRouter` 新增 `getOpenVPNServerConfig()`
- **日志抽象层**
  - 新增 `Log/IkuaiLogger` 接口与 `Log/ConsoleIkuaiLogger` 默认实现（零外部依赖）
  - `IkuaiRouter` 新增 `setLogger(IkuaiLogger)` / `getLogger()`，支持上层注入 SLF4J 桥接
- **异常分层体系**
  - 新增 `IkuaiRouterAuthException`（Result=10014 会话过期）
  - 新增 `IkuaiRouterNetworkException`（HTTP 通信失败、响应体为空）
  - 新增 `IkuaiRouterApiException`（API 业务失败，含 `getResultCode()`）
- **并发保护**
  - `IkuaiRouter` 新增 `portLock` 同步锁，保护端口查找与添加操作
  - 新增原子组合方法 `findAndAddNetMapping`（单接口）与 `findAndAddNetMappingMultiInterface`（多接口）
- **分页机制**
  - `RequestParamShow` 新增 `(type, limit)` 双参数构造函数，支持 `TYPE:"data,total"` 获取记录总数
  - `IkuaiRouter` 新增 `getAllLanHostInfoList(pageSize)` 自动翻页方法
- **安全增强**
  - `IkuaiRouter` / `RouterAgent` 新增 `destroy()` 方法，主动清除内存中的密码
- **枚举扩展**
  - `FuncName` 新增 `wan`、`pppuser`、`ppp_online`、`ppp_package`、`pppoe_server`、`openvpn_server`
  - `FuncName` 引入 `@JsonValue` 机制，解决 `openvpn-server` 含横杠无法作为 Java 枚举名的问题
  - `ActionType` 新增 `paylog_add`
- `NetMapping` 新增 `src_addr` 字段（源地址限制），此前该字段被静默丢弃，导致无法创建带源地址限制的端口映射规则

### Changed

- **HTTP 连接管理**：`OkHttpClient` 从每次请求新建改为每个 `RouterAgent` 实例持有一个，复用连接池与线程池
- **资源释放**：`login()` 与 `executeAction()` 改用 try-with-resources，确保 `Response` 在任何路径下都被关闭
- **线程安全**：`cookieStore` 从 `HashMap` 改为 `ConcurrentHashMap`
- **密码存储**：`RouterAgent.pwd` 从 `String` 改为 `char[]`
- **JSON 解析**：18 处重复的 `readTree → get → toString → readValue` 模式统一收敛为 `parseData()` 泛型方法，并内置 key 缺失检查
- **端口解析**：4 处重复的端口解析逻辑（约 30 行 × 4）抽取为 `parseUsedPorts()` 与 `parseWanPortInto()`
- **批量操作语义**：`downNetMappingByLanIp` 与 `delNetMappingByIpAddr` 由「遇错立即中断」改为「全部尝试执行后汇总错误」
- **命名规范**：`Online_user` 类重命名为 `OnlineUser`，`SystemStatus` 中对应 getter/setter 改为 `getOnlineUser` / `setOnlineUser`（通过 `@JsonProperty("online_user")` 保持 JSON 兼容）
- `pom.xml` 新增 `project.build.sourceEncoding=UTF-8`，解决 Windows 环境 Maven 默认 GBK 编码导致的中文注释编译失败

### Fixed

- 修复 `response.body()` 可能返回 null 导致的 NPE，改为显式判空并抛出 `IkuaiRouterNetworkException`
- 修复 SSL 上下文初始化失败时 `printStackTrace()` 吞掉异常、后续 NPE 无法定位根因的问题，改为抛出 `RuntimeException` 快速失败
- 启用此前被注释掉的认证失败检测逻辑（`Result == 10014`），现抛出 `IkuaiRouterAuthException`

### Performance

- **端口查找**：`isWanPortInUse`、`isWanPortInUseMultiInterface`、`findAvailableNetMappingWanPort`、`findAvailableNetMappingWanPortMultiInterface` 由 O(P×N) 双重遍历改为预建 `HashSet` + O(1) 查询
- **IP 查找**：`findAvailableIpAddr` 内层对 DHCPHost / DHCPStatic 列表的线性扫描改为预建 `HashSet<String>` + `contains()`。以 /24 子网、200 条记录为例，比较次数由约 50000 次降至 254 次

### Security

- 在 `login()` 的 MD5 处理代码处添加风险注释，说明 MD5 为 iKuai API 协议约束而非安全推荐
- `OpenVPNServer.toString()` 排除 `key` 字段（RSA 私钥），避免日志泄漏

### Notes

- **未实施项**：会话自动续期（`executeAction` 检测 10014 后自动 relogin）经评估不实施 —— 上层业务平台已通过 Factory + Redis 缓存 sesskey 形成闭环，SDK 内部自动 relogin 会导致新 sesskey 与 Redis 不一致
- **未实施项**：Entity 中 `inter_face` 字段重命名为 `interfaceName` 经评估暂缓 —— 涉及 8 个 Entity 共 76 处引用，且构成上层业务平台的 breaking change，现有 `@JsonProperty("interface")` 已保证序列化正确
- 上层业务平台适配说明见 `工作内容/SDK变更适配指南.md`
