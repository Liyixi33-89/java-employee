# 员工后台管理系统

Java 学习主线（《01-初级后端工程师（0-1.5年）学习路线》）的贯穿项目。

> 远程仓库：https://github.com/Liyixi33-89/java-employee
>
> ⚠️ **状态：V0.2 功能实现与自动化测试已完成，学习验收待自证。**
>
> - ✅ 代码：Maven 化、包分层、文件持久化、56 个测试、16 个端到端场景
> - ❌ 待自证：能解释失败的断言、能画出 Maven 生命周期、能说清每个设计取舍的理由
>
> 详见 [docs/V0.2-验收记录.md](docs/V0.2-验收记录.md)

## 学习文档（按阅读顺序）

| 版本 | 导读（纵切） | 知识点清单（横切） | 验收记录 |
|---|---|---|---|
| V0.1 | [Java零基础导读.md](docs/Java零基础导读.md)<br><sub>语法与单文件程序</sub> | [V0.1-知识点清单.md](docs/V0.1-知识点清单.md)<br><sub>69 项 + 36 道自测题</sub> | [V0.1-验收记录.md](docs/V0.1-验收记录.md) |
| V0.2 | [V0.2-Java零基础导读.md](docs/V0.2-Java零基础导读.md)<br><sub>Maven、包分层、文件 IO、测试</sub> | [V0.2-知识点清单.md](docs/V0.2-知识点清单.md)<br><sub>34 项新增 + 15 道自测题</sub> | [V0.2-验收记录.md](docs/V0.2-验收记录.md) |

**建议阅读顺序（V0.2）**：

1. 先读 [V0.2-Java零基础导读.md](docs/V0.2-Java零基础导读.md) —— 搞清 Maven / 包 / 文件 IO / 测试各自解决了什么痛点
2. 再读 §8「现在就该动手做的四件事」—— 亲手跑一遍，包括故意弄坏文件、故意让测试失败
3. 卡住时查 [V0.2-知识点清单.md](docs/V0.2-知识点清单.md) 定位到具体知识点
4. 最后按 [V0.2-验收记录.md](docs/V0.2-验收记录.md) §7 自证

## 环境要求

| 项 | 版本 |
|---|---|
| JDK | 21 |
| Maven | 3.9.x |
| JUnit | 5.12.2（由 Maven 自动下载） |

## 快速开始

```powershell
cd employee-admin

# 编译并启动（默认数据文件 data/employees.txt）
powershell -File build.ps1

# 运行全部测试
powershell -File build.ps1 -Task test

# 打包
powershell -File build.ps1 -Task build

# 运行全部练习程序
powershell -File build.ps1 -Task drill

# 端到端场景验证（16 组断言）
powershell -File run-samples.ps1
```

等价的 Maven 命令：

```powershell
mvn -q compile                                    # 只编译
mvn test                                          # 编译 + 跑测试
mvn -q package                                    # 打包成 target/employee-admin.jar
java -cp target/classes com.study.employee.Main   # 直接运行主类
```

## 目录结构

```
employee-admin/
├── pom.xml                        Maven 构建配置（依赖、插件、编码）
├── build.ps1                      一键脚本：run / test / build / drill
├── run-samples.ps1                端到端场景验证（带断言，失败退出非零）
├── data/employees.txt             默认数据文件（首次运行自动创建）
├── src/
│   ├── main/java/com/study/
│   │   ├── employee/
│   │   │   ├── Main.java                入口：选存储 → 组装 → 启动
│   │   │   ├── domain/                  领域对象（不含框架、不碰 IO）
│   │   │   │   ├── Employee.java
│   │   │   │   └── BusinessException.java
│   │   │   ├── service/                 业务规则（只依赖 store 接口）
│   │   │   │   └── EmployeeService.java
│   │   │   ├── store/                   存储层
│   │   │   │   ├── EmployeeStore.java       契约（接口）
│   │   │   │   ├── InMemoryStore.java       内存实现
│   │   │   │   ├── TextFileStore.java       文件实现
│   │   │   │   ├── EmployeeLineFormat.java  行编解码
│   │   │   │   └── StoreException.java      存储异常
│   │   │   └── ui/
│   │   │       └── ConsoleMenu.java         控制台交互
│   │   ├── drill/                    学习用独立实验（不影响主程序）
│   │   │   ├── BasicsDrill.java             基本类型/运算/短路/数组/传参/静态/字符串
│   │   │   ├── CollectionDrill.java         遍历修改集合/fail-fast/选型
│   │   │   ├── DeclareTypeDrill.java        声明接口 vs 声明实现
│   │   │   ├── DefensiveCopyDrill.java      防御性拷贝六种形态
│   │   │   ├── OopDrill.java                接口与多态
│   │   │   └── ErrorDrill.java              编译错误 / NPE 堆栈
│   │   └── pkgdemo/                  package 与分层演示
│   └── test/java/com/study/employee/
│       ├── AcceptanceTest.java              端到端验收测试（7 个）
│       ├── service/EmployeeServiceTest.java 业务规则单测（29 个）
│       └── store/TextFileStoreTest.java     文件存储测试（21 个）
└── docs/
```

> **注意**：`src/main/java/com/study/drill/` 与 `pkgdemo/` 是**学习演示**，
> 不属于产品代码。真实项目不会把练习题放进 main 里——这里保留是为了随时代码可跑。

## 分层与职责

```
          ┌──────────────────────────────────┐
          │  Main  选择存储实现 + 组装        │  ← 唯一知道"用内存还是文件"的地方
          └────────────────┬─────────────────┘
                           ↓ 构造注入
          ┌──────────────────────────────────┐
          │  ConsoleMenu  (ui)               │  ← 只做交互，不校验、不碰存储
          └────────────────┬─────────────────┘
                           ↓
          ┌──────────────────────────────────┐
          │  EmployeeService  (service)      │  ← 业务规则：校验、唯一性、排序
          └────────────────┬─────────────────┘
                           ↓ 只依赖接口
          ┌──────────────────────────────────┐
          │  EmployeeStore  (store 接口)      │  ← 契约
          └───────┬──────────────────┬───────┘
                  ↓                  ↓
          InMemoryStore        TextFileStore
           (测试/对照)          (真实持久化)
```

**依赖方向永远向内**：`ui` 依赖 `service`，`service` 依赖 `store` 接口，
`domain` 谁都不依赖。没有任何一层反向依赖 UI——这是能换存储的前提。

## 数据文件格式

一行一条记录，字段用 `|` 分隔：

```
# employee-admin data file (UTF-8, 一行一条: 工号|姓名|入职日期)
E001|张三|2024-03-01
E002|李四,别名|2023-07-15
```

| 规则 | 说明 |
|---|---|
| 编码 | 固定 UTF-8 |
| 分隔符 | `\|`（竖线）。姓名里**不允许**出现 `\|`，写入时校验并拒绝 |
| 换行 | 姓名里**不允许**出现 `\n` / `\r`（会让一行变两行，读回来错乱） |
| 注释 | 以 `#` 开头的行跳过 |
| 空行 | 跳过 |
| 逗号 | **允许**出现在姓名里（这正是没用逗号做分隔符的原因） |
| 日期 | `uuuu-MM-dd`，严格模式（`2024-02-30` 报错，不静默改成 `02-29`） |

## 业务规则

| 编号 | 规则 | 实现位置 |
|---|---|---|
| R1 | 工号必填、2—10 位字母或数字、全局唯一 | `EmployeeService.requireEmployeeNo` |
| R2 | 姓名必填、最多 20 字符、不含 `\|` 与换行 | `requireName` + `EmployeeLineFormat.encode` |
| R3 | 入职日期必填、`uuuu-MM-dd`、拒绝未来日期 | `requireHireDate` |
| R4 | 工号与入职日期创建后不可变 | `Employee` 字段为 `final` |
| R5 | 修改/删除先校验格式再校验存在性 | `requireExisting` |

## 当前功能

| 菜单 | 功能 |
|---|---|
| 1 | 新增员工（工号 + 姓名 + 入职日期） |
| 2 | 员工列表（按存储顺序） |
| 3 | 查询员工（按工号精确） |
| 4 | 修改员工（只改姓名，回车取消） |
| 5 | 删除员工（需输入 `DELETE` 确认） |
| 6 | 按姓名搜索（模糊、不区分大小写） |
| 7 | 按工号排序 |
| 8 | 按入职日期排序（新人在前） |
| 9 | 按姓名排序（V0.2 独立扩展） |
| 0 | 退出 |

## 命令行参数

```powershell
java -cp target/classes com.study.employee.Main                # 默认 data/employees.txt
java -cp target/classes com.study.employee.Main --memory       # 内存模式，不落盘
java -cp target/classes com.study.employee.Main --file D:/x.txt # 指定数据文件
java -cp target/classes com.study.employee.Main --help
```

## ⚠️ 存储能力边界（重要，不要高估）

这是**单进程教学存储，不是数据库**。

| 有 | 没有 |
|---|---|
| ✅ 正常退出后重启，数据还在 | ❌ 事务（两条记录要么都成功要么都失败） |
| ✅ 中文按 UTF-8 正确读写 | ❌ 并发控制（多进程同时写会互相覆盖） |
| ✅ 写失败时原文件不被损坏（临时文件 + 原子替换） | ❌ 崩溃恢复 / 断电保护 |
| ✅ 损坏记录明确报错并指出行号 | ❌ 索引、分页、复杂查询 |
| ✅ 文件缺失自动创建空数据 | ❌ 权限控制、审计日志 |

**具体风险**（要知道，不要指望它）：

1. **多进程同时写同一文件**：后写的覆盖前写的，没有锁。
2. **写到一半掉电**：用了临时文件 + `ATOMIC_MOVE` 降低风险，但若文件系统不支持原子移动，
   仍可能出现瞬时不一致。
3. **不是事务**：一次「修改 + 删除」若第二个操作失败，第一个已经落盘了，不会自动回滚。
4. **全量重写**：每次保存都重写整个文件，记录多了会慢（教学项目几十条，无感）。

以上限制在 V0.3 引入 MySQL 后由数据库承担。

## 验证方式

```powershell
powershell -File build.ps1 -Task test   # 56 个测试
powershell -File run-samples.ps1        # 16 组端到端场景（带断言）
```

场景覆盖：重启一致、中文读写、文件缺失创建、日期严格校验、
工号/姓名规则、分隔符安全、修改删除持久化、三种排序、
损坏文件报错且不清空、重复工号拒绝、内存模式、非法输入容错。

> 脚本用 `cmd` 重定向文件输入，而不是 PowerShell 管道——PS 5.1 管道会按
> 控制台代码页转码，中文姓名会变成 `??`。

## 下一版本 V0.3

MySQL 8.4 + JDBC：把 `TextFileStore` 换成 `JdbcStore`（同一个 `EmployeeStore` 接口），
学习 SQL、约束、事务、索引。业务层与服务层代码不应有任何改动——这是 V0.2 布局的意义。