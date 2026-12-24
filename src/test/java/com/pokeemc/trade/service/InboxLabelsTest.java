package com.pokeemc.trade.service;

import com.pokeemc.trade.model.DeliveryPreference;
import com.pokeemc.trade.model.ItemAsset;
import com.pokeemc.trade.model.PkmAsset;
import com.pokeemc.trade.persistence.InboxEntry;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InboxLabelsTest {

    @Test
    void itemAndPkmLabelsAreReadable() {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", "minecraft:diamond");
        nbt.putByte("Count", (byte) 3);
        ItemAsset item = new ItemAsset(UUID.randomUUID(), UUID.randomUUID(), nbt);
        assertEquals("minecraft:diamond x3", InboxLabels.labelOf(item));

        PkmAsset pkm = new PkmAsset(UUID.randomUUID(), UUID.randomUUID(), 50, "op", true);
        assertEquals("PKM 50", InboxLabels.labelOf(pkm));
    }

    @Test
    void pendingLineKeepsState() {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", "minecraft:emerald");
        nbt.putByte("Count", (byte) 1);
        InboxEntry entry = InboxEntry.pending(UUID.randomUUID(), UUID.randomUUID(),
                new ItemAsset(UUID.randomUUID(), UUID.randomUUID(), nbt),
                DeliveryPreference.defaults(), 1L, 1L);
        var line = InboxLabels.lineOf(entry);
        assertEquals("PENDING", line.state());
        assertTrue(line.label().contains("emerald"));
    }
}
