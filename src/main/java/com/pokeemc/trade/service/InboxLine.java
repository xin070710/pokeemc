package com.pokeemc.trade.service;

import java.util.UUID;

/** 收件箱可见列表的一行：只含展示摘要，不含完整 NBT。 */
public record InboxLine(
        UUID entryId,
        String kind,
        String label,
        String state
) {
}
