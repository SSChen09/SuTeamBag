# SuTeamBag

[![Build](https://github.com/SSChen09/SuTeamBag/actions/workflows/build.yml/badge.svg)](https://github.com/SSChen09/SuTeamBag/actions/workflows/build.yml)

SuTeamBag 是一个 Paper 服务端插件，为每个团队提供一个**共享的 54 格背包**，并支持团队创建、审批加入、编号邀请、队长管理以及管理员备份恢复。

同一个 JAR 同时适用于 **Paper 26.3.x** 和 **Paper 26.4.x**，需要 **Java 25**。

## 功能特性

- 每个团队拥有独立的 54 格共享背包，成员打开的是同一个背包
- 创建团队时自动生成 5 位团队编号（小写字母 `a-z` + 数字 `0-9`）
- 加入需要申请，队长会在聊天栏收到可点击的 **[接受] / [拒绝]** 按钮，也可使用命令审批
- 队长可重命名团队、踢出成员、解散团队；团队成员可查看编号、主动退队
- 团队数据（成员、队长、编号、创建时间、背包内容）持久化为 YAML
- 记录成员在团队背包中取出/放入物品的日志
- 管理员可查看所有团队、打开任意团队背包、强制解散团队，并备份/恢复全部团队数据

## 环境要求

| 项目 | 要求 |
| --- | --- |
| 服务端 | Paper 26.3.x 或 26.4.x |
| Java | 25 |
| 构建 | GitHub Actions（Temurin JDK 25 + Gradle 9.9.4） |

## 构建与下载

构建只在 GitHub Actions 中完成，配置见 [`.github/workflows/build.yml`](.github/workflows/build.yml)。

- 触发方式：推送到任意分支、创建 Pull Request、或手动触发 `workflow_dispatch`
- 每次构建成功后，产物以 Artifact **`SuTeamBag`** 上传，解压后得到 `SuTeamBag-1.0.0.jar`
- 下载位置：GitHub 仓库的 **Actions → 对应运行 → Artifacts → SuTeamBag**
- 产物保留 14 天，过期后重新触发一次构建即可

## 兼容性

- 构建使用 `io.papermc.paper:paper-api:26.3.build.278-stable` 编译，`plugin.yml` 中 `api-version: '26.3'`
- Paper 26.3.x 可直接加载；Paper 26.4.x（以及 26.4.1.x）接受较低的 API 版本，因此同一个 JAR 也可在 26.4 上加载
- 26.3 与 26.4 均要求 Java 25；两者使用的 Adventure 均为 5.2.0
- 当前 26.3 为 stable 线，26.4 系列仍处于 alpha/beta
- 注意：如果服务端在配置中显式设置了 `settings.minimum-api: 26.4`，则 `api-version: '26.3'` 的插件会被拒绝加载；默认未设置该限制

## 安装

1. 从 GitHub Actions 对应运行的 Artifacts 中下载 `SuTeamBag` 并解压，得到 `SuTeamBag-1.0.0.jar`
2. 将 JAR 放入服务端的 `plugins/` 目录
3. 重启服务端
4. 首次启动后会自动生成数据目录 `plugins/SuTeamBag/`

## 命令

所有命令均由玩家执行，统一前缀 `/stbag`。

| 命令 | 说明 | 权限 |
| --- | --- | --- |
| `/stbag` | 打开所在团队的背包；未加入团队时显示帮助 | 所有玩家 |
| `/stbag create <名称>` | 创建团队并成为队长，自动生成 5 位编号 | 所有玩家 |
| `/stbag join <5位编号>` | 向指定编号的团队发送加入申请 | 所有玩家 |
| `/stbag accept <玩家名>` | 批准在线玩家的加入申请 | 队长 |
| `/stbag deny <玩家名>` | 拒绝在线玩家的加入申请 | 队长 |
| `/stbag requests` | 查看待审批的加入申请 | 队长 |
| `/stbag code` | 查看自己团队的编号 | 团队成员 |
| `/stbag rename <新名称>` | 重命名团队（保留编号和背包内容） | 队长 |
| `/stbag kick <玩家名>` | 踢出在线成员（不能踢自己） | 队长 |
| `/stbag leave` | 离开当前团队（队长需使用解散） | 团队成员 |
| `/stbag delete` | 解散团队，需再次输入 `/stbag delete confirm` 确认 | 队长 |
| `/stbag list` | 查看所有团队（编号、队长、人数、剩余格子、创建时间） | `suteambag.admin` |
| `/stbag open <团队编号>` | 打开指定团队的共享背包 | `suteambag.admin` |
| `/stbag forcedelete <团队编号>` | 强制解散团队，需再输入 `/stbag forcedelete <编号> confirm` | `suteambag.admin` |
| `/stbag backup` | 将所有团队数据打包备份为 ZIP | `suteambag.admin` |
| `/stbag backups` | 查看已有备份文件 | `suteambag.admin` |
| `/stbag restore <备份文件名>` | 从指定备份恢复团队数据（会覆盖当前团队数据） | `suteambag.admin` |

### 权限节点

| 权限 | 默认 | 说明 |
| --- | --- | --- |
| `suteambag.admin` | OP | 允许使用管理员命令（`list`、`open`、`forcedelete`、`backup`、`backups`、`restore`） |

## 数据存储

插件数据位于服务端的 `plugins/SuTeamBag/` 目录：

| 路径 | 内容 |
| --- | --- |
| `teams/<团队名>.yml` | 团队数据：成员 UUID、队长 UUID、团队编号、创建时间、背包物品 |
| `backups/backup_<yyyy-MM-dd_HH-mm-ss>.zip` | 管理员执行 `/stbag backup` 生成的备份 |
| `logs/<团队名>.log` | 团队背包物品操作的日志 |

## 项目结构

```text
.
├── .github/workflows/build.yml     # GitHub Actions 构建工作流
├── build.gradle.kts                # Gradle 构建配置（Paper 26.3 API / Java 25）
├── settings.gradle.kts
├── gradle/wrapper/                 # Gradle 9.9.4 Wrapper
├── gradlew / gradlew.bat
└── src/main/
    ├── java/com/suteambag/
    │   ├── SuTeamBag.java          # 插件入口
    │   ├── TeamBagCommand.java     # /stbag 命令实现
    │   ├── TeamBagListener.java    # 背包事件与玩家加入事件
    │   ├── TeamBagTabCompleter.java
    │   ├── TeamLogger.java         # 物品操作日志
    │   └── TeamManager.java        # 团队与背包数据管理、YAML 持久化
    └── resources/plugin.yml
```
