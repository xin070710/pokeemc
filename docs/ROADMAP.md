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
- 交易 GameTest 3 条，GameTest 全绿
- `/poketrade emc party` 队伍估价

## 第 3 轮（已完成）

- 再次复核版本，结论未变
- 收件箱可见列表（界面 + 命令）
- 用客户端状态测试模拟双端界面流
- GameTest 验证非零手续费成交、取消退费、重连领取、满包收件箱
- 凝聚器默认目标上限 100000 EMC

## 第 4 轮（已完成）

- 再次复核版本，结论未变
- 修复同 revision 确认/锁定快照被客户端丢弃的问题
- 双端状态流、锁定后取消、手续费重启恢复、100% 手续费与余额不足 GameTest
- `/poketrade emc sellparty`：传说保护、保留最后一只、每日上限

## 第 5 轮（已完成）

- 再次复核版本，结论未变
- 同进程双端包驱动覆盖邀请到成交、乱序确认、重复包和掉线关闭
- GameTest 用真实背包跑包驱动成交，并用 8 笔手续费成交加取消做余额浸泡
- `/poketrade emc sellpc` 延续传说保护与每日上限
- 人工实机项单独记在 `docs/TRADE_MANUAL_CHECKLIST.md`，不再把同一句建议空转到下一轮

## 第 6 轮优先

1. 学习模式与凝聚器上限的生存曲线还可以再收紧。
2. 交易界面按钮与真实客户端渲染仍只能在有图形客户端时核对，清单见人工检查表。
3. sellpc / sellparty 的实机 Pixelmon 存储同步需要进游戏看一次。

## 明确不做（直到前置出现）

- 不发布 26.x 或 1.21.2+ 的“已支持”构建。
- 不把 Cobblemon 或非官方 Pixelmon 分支写成官方兼容，除非单独开适配并实测。
- 不把 ProjectE 改成硬依赖。

## 已知限制

- 玩家交易依赖服务端主线程与 SavedData；跨服交易不在范围内。
- 编译需要本地 `libs/pixelmon.jar` 或仓库旁的 `../pixelmon.jar`。
- GameTest 需要同一份 Pixelmon jar，且 `runGameTestServer` 不能开 configuration cache。
- 宝可梦 EMC 只能通过 `/poketrade emc sellparty` 或 `/poketrade emc sellpc` 兑换，且受传说保护与每日上限约束。
- 真人双客户端界面和专用服务器手续费浸泡仍需按 `docs/TRADE_MANUAL_CHECKLIST.md` 人工核对。
