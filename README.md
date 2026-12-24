# PokeEMC

> **让宝可梦世界拥有等价交换的无限可能。**

基于「等价交换」理念、面向 **Pixelmon（像素宝可梦重铸）** 的 NeoForge 附属模组：自研 EMC/PKM 经济，加上交易所、远程仓储和玩家交易。

[![NeoForge](https://img.shields.io/badge/NeoForge-1.21.1-blue)](#)
[![Version](https://img.shields.io/badge/version-1.0.0--beta.19-orange)](#)

---

## 中文说明

PokeEMC 把等价交换带进 Pixelmon 生存：物品有 EMC（本模组里也叫 PKM / 宝可元），可以卖给交易所、用转化桌兑换，也可以和另一名玩家做托管交易。

**当前能玩的组合只有一种：Minecraft 1.21.1 + NeoForge 21.1.x + Pixelmon。**  
截至 2026-12-24，Minecraft 最新正式版是 **26.4.1**，但 Pixelmon 官方仍只提供 1.21.1（以及更老的 1.20.2 / 1.20.1 / 1.16.5 / 1.12.2）。没有 Pixelmon 的版本，本模组不能宣称支持。详见 [`docs/VERSION_SUPPORT.md`](docs/VERSION_SUPPORT.md)。

### 特性

- **交易所与购物车** — 三栏界面、批量买入、背包/仓储出售、钱包同步
- **等价交换** — EMC 价值、能量凝聚器、转化桌、便携转化桌
- **远程仓储** — 浏览箱子/潜影盒/凝聚器，搜索、ACL、认领保护
- **玩家交易** — 物品、宝可元、宝可梦托管交易；锁定倒计时后自动成交；掉线取消并退回托管；双方掉线也不会复制或吞掉资产；收件箱可在界面里逐条查看
- **估价命令** — `/poketrade emc` 查看手持物品价值；`/poketrade emc party` 与 `/poketrade emc pc` 查看队伍和 PC 的宝可梦 EMC 估价；`/poketrade emc sellparty <格> confirm` 与 `/poketrade emc sellpc <箱> <格> confirm` 在传说保护与每日上限内兑换普通宝可梦
- **手续费** — 钱包已用幂等账本包装；服务器把 `trade.feePercent` 设为大于 0 即可收取百分比手续费

### 安装

1. 安装 NeoForge 1.21.1（Pixelmon 9.4.x 需要 21.1.248 或更高）并启动一次；
2. 把 Pixelmon 放进 `mods`；
3. 把 PokeEMC 的 `.jar` 放进 `mods`；
4. 客户端与服务端必须使用同一协议版本（当前为 **10**）。
5. 交易结束后若物品未到账，打开交易界面的「收件箱」或使用 `/poketrade trade claim`；`/poketrade trade inbox` 会列出每一条未领取资产。
6. `/poketrade emc party` 可查看队伍宝可梦的 EMC 估价。`/poketrade emc sellparty <1-6>` 与 `/poketrade emc sellpc <箱> <格>` 先预览，末尾加 `confirm` 才兑换；传说、幻兽、究极异兽、蛋和悖谬种不能卖；默认单笔最多 3000 EMC、每天最多 5000 EMC。出售成功后会提示队伍剩余估价；PC 出售还会提示剩余可兑换只数。`/poketrade emc sellstatus` 可查看剩余额度。人工实机检查见 [`docs/TRADE_MANUAL_CHECKLIST.md`](docs/TRADE_MANUAL_CHECKLIST.md)。

### 从源码构建

需要 **JDK 21**。Pixelmon 不能再分发，请自行把 jar 放到 `libs/pixelmon.jar`（或仓库旁边的 `../pixelmon.jar`）。

```bash
./gradlew build
```

Windows 若 Gradle worker 仍按 GBK 读参数文件，可临时加上 `-Dfile.encoding=GBK`。默认已改为 UTF-8，便于 Linux / CI。

### 玩家交易怎么保证安全

- 报价物品会先离开背包，进入托管，确认前不能拿去别处用；
- 双方确认同一 revision 后锁定 3 秒，到期由服务端 tick 提交；
- 提交之后所有权切换不可回滚，未领到的东西进收件箱，登录再领；
- 任一方在提交前掉线：交易取消，托管退回原主收件箱；
- 双方同时掉线：同样取消并分别退回，不会各留一份。

### 路线与已知限制

- 路线图：[`docs/ROADMAP.md`](docs/ROADMAP.md)
- 第 1 轮审计：[`docs/AUDIT_ROUND1.md`](docs/AUDIT_ROUND1.md)
- 玩家交易已接上提交与掉线处理，仍需在真实 Pixelmon 客户端里走一遍
- 仅支持 NeoForge 1.21.1

---

## English summary

PokeEMC is a Pixelmon addon for **NeoForge 1.21.1**. It ships its own EMC economy (it does not require ProjectE), an exchange, remote storage, and escrowed player trading.

As of 2026-12-24 the latest Minecraft Java release is **26.4.1**. Official Pixelmon builds still stop at **1.21.1**. This project therefore supports only 1.21.1 until Pixelmon publishes a later version. See [`docs/VERSION_SUPPORT.md`](docs/VERSION_SUPPORT.md).

Build with JDK 21 after placing Pixelmon at `libs/pixelmon.jar`:

```bash
./gradlew build
```

## 下载

- GitHub Releases：以本仓库发布页为准
- CurseForge / Modrinth / MC百科：`[发布后补链接]`

## 致谢

- EMC 机制致敬 ProjectE / Equivalent Exchange，本模组为独立实现的附属，不捆绑 ProjectE；
- 本模组与 Pixelmon 官方无隶属关系；
- 测试版请先备份存档。
