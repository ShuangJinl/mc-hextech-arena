# 海克斯竞技场

为海克斯对局提供兵线、防御塔、设施和经济结算。

## 功能

- 与hexmayhem集成
- 兵线、塔和泉水
- 金币与泉水属性锻造

## 运行环境

- 模组 ID `hexarena`
- Minecraft `1.21`，Fabric，具体依赖见 `fabric.mod.json` 和构建文件。
- 使用 JDK 21 或构建配置指定的 Java 版本。

## 使用方法

源码注册的指令节点包括 `ha`、`status`、`forge`、`gold`、`balance`、`give`、`rate`、`price`、`wave`、`interval`、`start`、`training`、`stop`、`reload`、`validate`、`mark`、`clear_lane`、`building`、`relic`、`xp`、`spend`、`try_spend`、`multiplier`。在聊天栏输入根指令后按 Tab 查看参数补全，权限限制由服务端检查。

## 构建

在 `.` 目录执行。

```powershell
.\gradlew.bat build
```

构建产物位于该目录的 `build/libs`。选择普通模组 JAR 安装，源码 JAR 用于阅读。需要对应版本的 Fabric Loader、Fabric API 及声明的其他前置。

本项目包含构建文件引用的本地依赖，清单见 `libs`。这些依赖的版权和许可归原作者，具体版本应与 `build.gradle` 保持一致。

## 代码阅读

- `src/main/java` 存放实现，客户端、命令、网络和玩法逻辑按包组织。
- `src/main/resources` 存放模组元数据、Mixin、语言与素材。
- `gradle.properties` 和 `build.gradle` 声明版本与依赖。
- `DEVELOPMENT.md` 保留原有详细说明，可继续查阅完整玩法、指令及维护记录。

## 发布快照与许可

本仓库整理自地图开发工作区，记录于 2026-11-29。源码快照可能与造图端当前安装版本存在差异，未在此次归档中重新构建或逐项验收。

现有 LICENSE、素材署名与第三方许可文件均沿用。未单独声明授权的代码或素材，使用前需联系对应权利人。
