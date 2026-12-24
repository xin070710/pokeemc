# PokeEMC 路线图

24 小时迭代会持续多轮。本文件记录已经核实的现状，以及后续轮次该做什么。

## 第 1 轮（已完成）

- 审计仓库并让 Linux/CI 能构建
- 查清 2026-12 的真实版本与依赖
- 补上玩家交易在实机上的提交、掉线与关闭同步
- 写下诚实的版本策略
- 增加 EMC 查询与算术测试

## 第 2 轮（已完成）

- 复核版本：Pixelmon 仍只有 1.21.1，26.x 继续阻塞
- 钱包幂等账本，PENDING 资金操作可重试
- `trade.feePercent` 可真正启用
- 交易结束/登录收件箱提示，inbox 与 admin recover 命令
- 交易 GameTest 3 条，GameTest 全绿（57）
- `/poketrade emc party` 队伍估价

## 第 3 轮优先

1. 真实双客户端走通交易 UI（邀请按钮、报价、锁定倒计时、结束提示）。本环境已跑 GameTest，但没有两名真人客户端。
2. 手续费在专用服务器上用非零 `feePercent` 做一次成交与取消退费。
3. 收件箱满包时的可见列表，而不只是条目数。
4. 宝可梦 EMC 仍只估价。若要做“放生换 EMC”，必须先做产出上限与传说/幻兽保护。
5. 凝聚器与转化桌的生存进度，避免开局就能换大师球。

## 明确不做（直到前置出现）

- 不发布 26.x 或 1.21.2+ 的“已支持”构建。
- 不把 Cobblemon 或非官方 Pixelmon 分支写成官方兼容，除非单独开适配并实测。
- 不把 ProjectE 改成硬依赖。

## 已知限制

- 玩家交易依赖服务端主线程与 SavedData；跨服交易不在范围内。
- 编译需要本地 `libs/pixelmon.jar` 或仓库旁的 `../pixelmon.jar`。
- GameTest 需要同一份 Pixelmon jar，且 `runGameTestServer` 不能开 configuration cache。
- 宝可梦 EMC 目前不能卖给交易所。
