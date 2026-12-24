# 第 1 轮审计

第 2 轮更新见文末。

日期：2026-12-24

## 仓库原来是什么状态

这不是空壳。`master` 上已经是 **PokeEMC 1.0.0-beta.1**，面向 NeoForge 1.21.1 + Pixelmon：

- EMC/PKM 价值、转化桌、便携转化桌、能量凝聚器
- 交易所、购物车、远程仓储、ACL、防爆/防活塞
- 玩家交易：托管、状态机、收件箱、崩溃恢复、大量 JVM 测试
- 公开 API 模块 `poketrade-api`

文档把玩家交易标成“测试中 / 尚未完善”。代码里交易核心已经写了很多，但实机调度缺了关键一环。

## 构建问题

- `gradle.properties` 写死了 Windows JDK 路径和 GBK，Linux 无法直接构建。
- `build.gradle` 把 NeoForge Maven 重定向到本机 `127.0.0.1:18080` 代理，没有代理就会失败。
- `.gitignore` 忽略全部 `*.jar`，连 `gradle-wrapper.jar` 都没进仓库。
- 编译依赖仓库外的 `pixelmon.jar`，仓库本身不带这份文件。

## 交易上真正没做完的部分

1. **锁定倒计时结束后没有人调用 `commit()`。** `commit` 只出现在测试里。定时任务只取消过期的 INVITED/OPEN。双方确认后，交易会停在 LOCKED，直到重启服务器才被 `recoverAll` 推进。
2. **没有掉线处理。** 没有 `PlayerLoggedOut` 监听。一方掉线后，托管物品会一直留在报价里，直到超时。
3. **交易结束后客户端收不到关闭通知。** 取消或成交会删掉服务端交易，但快照广播在 `snapshot()` 为空时直接返回，界面会继续显示旧报价。

资产托管、revision 确认、收件箱幂等这些基础是有的。缺的是把它们接到真实服务器生命周期上。

## 版本结论

见 [`VERSION_SUPPORT.md`](VERSION_SUPPORT.md)。能做的是 1.21.1。26.x 被 Pixelmon 缺席卡住，不能假装支持。

## 第 2 轮补记

- 再次核实 Pixelmon / NeoForge / Minecraft 版本，结论未变。
- 钱包幂等、手续费开关、收件箱提示、交易 GameTest 已补上。
- `./gradlew build` 与 `runGameTestServer` 均通过。
