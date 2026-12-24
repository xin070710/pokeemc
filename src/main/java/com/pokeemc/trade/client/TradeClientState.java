package com.pokeemc.trade.client;

import com.pokeemc.trade.model.AssetPageKind;
import com.pokeemc.trade.network.TradeAssetPagePacket;
import com.pokeemc.trade.network.TradeDirectoryPacket;
import com.pokeemc.trade.network.TradeInboxPacket;
import com.pokeemc.trade.network.TradeSnapshotPacket;
import com.pokeemc.trade.service.InboxLine;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 玩家交易客户端缓存状态（计划 5.4，Task 9）。
 * <p>
 * 职责：保存当前活动交易快照、在线目录、按 kind+page 的资产页，并做防旧包覆盖：
 * 更旧的 revision 丢弃；同一 revision 只接受状态或确认位向前的快照。资产页 assetRevision 必须大于等于当前值才会替换。
 * 退出世界（或切换服务器）时必须调用 {@link #clear()} 清空全部缓存，避免跨服务器泄漏。
 * <p>
 * 纯 JVM 可测：只依赖网络层纯 record（{@link TradeSnapshotPacket} 等），不触碰 MC 客户端类型。
 */
public class TradeClientState {

    /** 客户端全局单例：网络层 S2C handler 写入，{@code PlayerTradeScreen} 读取 */
    public static final TradeClientState INSTANCE = new TradeClientState();

    private TradeSnapshotPacket snapshot;
    private UUID selfPlayerId;
    private TradeDirectoryPacket directory;
    private boolean lastClosePendingInboxHint;
    private byte lastCloseReason = com.pokeemc.trade.network.TradeClosedPacket.REASON_ENDED;
    private List<InboxLine> inboxLines = List.of();
    private final Map<PageKey, TradeAssetPagePacket> assetPages = new LinkedHashMap<>();

    /**
     * 处理新快照。更旧的 revision 丢弃。
     * 确认与锁定不会推进 revision，因此同一 revision 但状态/确认位变化的快照必须覆盖，
     * 否则双端界面会停在“已报价、未确认”。
     */
    public void onSnapshot(TradeSnapshotPacket p) {
        if (!TradeSnapshotProgress.accepts(snapshot, p)) {
            return;
        }
        snapshot = p;
        selfPlayerId = p.selfPlayer().playerId();
    }

    /** 交易结束：仅当关闭的是当前快照对应交易时清空，避免误清下一笔交易 */
    public void onClosed(UUID tradeId) {
        onClosed(tradeId, com.pokeemc.trade.network.TradeClosedPacket.REASON_ENDED);
    }

    public void onClosed(UUID tradeId, byte reason) {
        if (snapshot != null && snapshot.tradeId().equals(tradeId)) {
            snapshot = null;
            assetPages.clear();
            lastClosePendingInboxHint = true;
            lastCloseReason = reason;
        }
    }

    public byte lastCloseReason() {
        return lastCloseReason;
    }

    /** 界面读取后清除“请检查收件箱”提示，避免每帧重复刷屏。 */
    public boolean consumeCloseHint() {
        boolean hint = lastClosePendingInboxHint;
        lastClosePendingInboxHint = false;
        return hint;
    }

    public boolean hasCloseHint() {
        return lastClosePendingInboxHint;
    }

    /** 处理目录响应；目录无版本号，直接替换 */
    public void onDirectory(TradeDirectoryPacket p) {
        directory = p;
    }

    /** 处理资产页；assetRevision 严格更旧的不覆盖（同 kind+page） */
    public void onAssetPage(TradeAssetPagePacket p) {
        PageKey key = new PageKey(p.kind(), p.page());
        TradeAssetPagePacket cur = assetPages.get(key);
        if (cur != null && p.assetRevision() < cur.assetRevision()) {
            return;
        }
        assetPages.put(key, p);
    }

    /** 当前活动交易快照；无则 empty */
    public Optional<TradeSnapshotPacket> snapshot() {
        return Optional.ofNullable(snapshot);
    }

    /** 本机玩家 UUID（从最近一次快照的 self 侧推导） */
    public UUID selfPlayerId() {
        return selfPlayerId;
    }

    /** 是否有活动交易（已收到过快照且未清空） */
    public boolean hasActiveTrade() {
        return snapshot != null;
    }

    /** 最新在线目录；无则 empty */
    public Optional<TradeDirectoryPacket> directory() {
        return Optional.ofNullable(directory);
    }

    /** 指定 kind+page 的资产页；未缓存返回 null */
    public TradeAssetPagePacket assetPage(AssetPageKind kind, int page) {
        return assetPages.get(new PageKey(kind, page));
    }

    public void onInbox(TradeInboxPacket packet) {
        inboxLines = packet.lines();
    }

    public List<InboxLine> inboxLines() {
        return inboxLines;
    }

    /** 退出世界/切换服务器：清空全部缓存（快照、身份、目录、资产页） */
    public void clear() {
        snapshot = null;
        selfPlayerId = null;
        directory = null;
        assetPages.clear();
        inboxLines = List.of();
        lastClosePendingInboxHint = false;
        lastCloseReason = com.pokeemc.trade.network.TradeClosedPacket.REASON_ENDED;
    }

    /** 资产页缓存键：类别 + 页码 */
    private record PageKey(AssetPageKind kind, int page) {
    }
}
