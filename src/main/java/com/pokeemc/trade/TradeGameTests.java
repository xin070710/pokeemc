package com.pokeemc.trade;

import com.mojang.authlib.GameProfile;
import com.pokeemc.trade.asset.MinecraftPlayerInventoryStore;
import com.pokeemc.trade.asset.PlayerInventoryStore;
import com.pokeemc.trade.asset.PokemonStoragePort;
import com.pokeemc.trade.asset.WalletAccount;
import com.pokeemc.trade.asset.WalletPort;
import com.pokeemc.trade.service.PkmPercentageFeePolicy;
import com.pokeemc.trade.model.PlayerTrade;
import com.pokeemc.trade.model.TradeId;
import com.pokeemc.trade.model.TradeStatus;
import com.pokeemc.trade.service.NoFeePolicy;
import com.pokeemc.trade.service.PlayerStorageResolver;
import com.pokeemc.trade.service.ThreadChecker;
import com.pokeemc.trade.service.TradeCapabilityService;
import com.pokeemc.trade.service.TradeRecoveryService;
import com.pokeemc.trade.service.TradeServiceImpl;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.time.Clock;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 玩家交易 GameTest：在真实 Minecraft 背包上走邀请 → 报价 → 确认 → 锁定提交，
 * 以及掉线取消后资产回到原主。使用独立 FakePlayer，不依赖 GameTest 在线列表。
 */
@GameTestHolder("poketrade")
@PrefixGameTestTemplate(false)
public class TradeGameTests {

    private static final String BATCH = "trade";

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void itemTradeCommitsAfterLock(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
        fx.b.getInventory().setItem(0, new ItemStack(Items.EMERALD, 2));

        TradeId id = fx.open();
        long rev = fx.service.offerItem(fx.idA, id, 1, 0, 3).revision();
        rev = fx.service.offerItem(fx.idB, id, rev, 0, 2).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        helper.assertTrue(fx.repo.getTrade(id).orElseThrow().status() == TradeStatus.LOCKED,
                "both confirms must lock");

        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.tick();

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "locked trade must commit on tick");
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 3, "B should receive diamonds");
        helper.assertTrue(count(fx.a, "minecraft:emerald") == 2, "A should receive emeralds");
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 0, "A must not keep diamonds");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void disconnectCancelsAndReturnsItems(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 4));
        TradeId id = fx.open();
        fx.service.offerItem(fx.idA, id, 1, 0, 4);
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 0, "offered items leave inventory");

        fx.resolver.online.remove(fx.idA);
        fx.service.onDisconnect(fx.idA);
        fx.service.claim(fx.idA);

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "disconnect must cancel open trade");
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 4, "escrow must return to original owner");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void bothDisconnectDuringLockDoesNotDuplicate(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 1));
        fx.b.getInventory().setItem(0, new ItemStack(Items.EMERALD, 1));
        TradeId id = fx.open();
        long rev = fx.service.offerItem(fx.idA, id, 1, 0, 1).revision();
        rev = fx.service.offerItem(fx.idB, id, rev, 0, 1).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);

        fx.resolver.online.remove(fx.idA);
        fx.resolver.online.remove(fx.idB);
        fx.service.onDisconnect(fx.idA);
        fx.service.onDisconnect(fx.idB);
        fx.resolver.online.add(fx.idA);
        fx.resolver.online.add(fx.idB);
        fx.service.claim(fx.idA);
        fx.service.claim(fx.idB);

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "both disconnect must cancel lock");
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 1, "A diamond returned once");
        helper.assertTrue(count(fx.b, "minecraft:emerald") == 1, "B emerald returned once");
        helper.assertTrue(count(fx.a, "minecraft:emerald") == 0, "A must not receive B offer");
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 0, "B must not receive A offer");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void bothPlayersCancelReturnsItemsOnce(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
        fx.b.getInventory().setItem(0, new ItemStack(Items.EMERALD, 1));
        TradeId id = fx.open();
        long rev = fx.service.offerItem(fx.idA, id, 1, 0, 2).revision();
        rev = fx.service.offerItem(fx.idB, id, rev, 0, 1).revision();

        helper.assertTrue(fx.service.cancel(fx.idA, id, rev).success(), "first cancel must succeed");
        helper.assertTrue(!fx.service.cancel(fx.idB, id, rev).success(), "second cancel must fail");
        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "cancelled trade must be removed");
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 2, "A diamond returned once");
        helper.assertTrue(count(fx.b, "minecraft:emerald") == 1, "B emerald returned once");
        helper.assertTrue(count(fx.a, "minecraft:emerald") == 0, "A must not receive B offer");
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 0, "B must not receive A offer");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void realPartyPokemonTradeSwapsOnce(GameTestHelper helper) {
        Fixture fx = Fixture.createWithPokemon(helper.getLevel());
        var partyA = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPartyNow(fx.a);
        var partyB = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPartyNow(fx.b);
        helper.assertTrue(partyA != null && partyB != null, "Pixelmon party storage must be available");
        var pikachu = com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory.create(
                com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies.PIKACHU.getValue().orElseThrow());
        var rattata = com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory.create(
                com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies.get("rattata").orElseThrow().getValue().orElseThrow());
        var eevee = com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory.create(
                com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies.get("eevee").orElseThrow().getValue().orElseThrow());
        var magikarp = com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory.create(
                com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies.get("magikarp").orElseThrow().getValue().orElseThrow());
        pikachu.setLevel(5);
        rattata.setLevel(5);
        eevee.setLevel(5);
        magikarp.setLevel(5);
        partyA.set(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, 0), pikachu);
        partyA.set(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, 1), rattata);
        partyB.set(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, 0), eevee);
        partyB.set(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, 1), magikarp);

        TradeId id = fx.open();
        long rev = fx.service.offerPokemon(fx.idA, id, 1,
                com.pokeemc.trade.service.PokemonLocator.party(0)).revision();
        rev = fx.service.offerPokemon(fx.idB, id, rev,
                com.pokeemc.trade.service.PokemonLocator.party(0)).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.tick();

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "pokemon trade must commit");
        helper.assertTrue(partyA.get(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, 1)) != null,
                "A keeps the unoffered Pokemon");
        helper.assertTrue(partyB.get(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, 1)) != null,
                "B keeps the unoffered Pokemon");
        helper.assertTrue(hasSpecies(partyA, "eevee"), "A receives B's offered Pokemon once");
        helper.assertTrue(hasSpecies(partyB, "pikachu"), "B receives A's offered Pokemon once");
        helper.assertTrue(!hasSpecies(partyA, "pikachu"), "A must not keep the offered Pikachu");
        helper.assertTrue(!hasSpecies(partyB, "eevee"), "B must not keep the offered Eevee");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void inviteTimeoutRemovesPendingTrade(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        TradeId id = fx.service.invite(fx.idA, fx.idB).tradeId();
        helper.assertTrue(fx.repo.getTrade(id).orElseThrow().status() == TradeStatus.INVITED,
                "invite must stay pending before timeout");

        fx.clock.advance(PlayerTrade.INVITE_TIMEOUT_MILLIS + 1);
        fx.recovery.tick();

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "expired invite must be removed");
        helper.assertTrue(!fx.service.accept(fx.idB, id, 0).success(), "late accept must fail");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void openTradeTimeoutReturnsItemsOnce(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 3));
        TradeId id = fx.open();
        fx.service.offerItem(fx.idA, id, 1, 0, 3);
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 0, "offered items leave inventory");

        fx.clock.advance(PlayerTrade.DEFAULT_TIMEOUT_MILLIS + 1);
        fx.recovery.tick();
        fx.recovery.tick();

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "expired open trade must cancel");
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 3, "timeout must return items once");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void shutdownFlushCommitsExpiredLockOnce(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
        fx.b.getInventory().setItem(0, new ItemStack(Items.EMERALD, 1));
        TradeId id = fx.open();
        long rev = fx.service.offerItem(fx.idA, id, 1, 0, 2).revision();
        rev = fx.service.offerItem(fx.idB, id, rev, 0, 1).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.tick();
        fx.recovery.recoverAll();

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "shutdown flush must finish expired lock");
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 2, "B receives diamonds once");
        helper.assertTrue(count(fx.a, "minecraft:emerald") == 1, "A receives emerald once");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void realPcPokemonTradeSwapsOnce(GameTestHelper helper) {
        Fixture fx = Fixture.createWithPokemon(helper.getLevel(),
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa5"),
                UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb6"));
        var pcA = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPCForPlayerNow(fx.a);
        var pcB = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPCForPlayerNow(fx.b);
        helper.assertTrue(pcA != null && pcB != null, "Pixelmon PC storage must be available");
        var pikachu = com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory.create(
                com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies.PIKACHU.getValue().orElseThrow());
        var eevee = com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory.create(
                com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies.get("eevee").orElseThrow().getValue().orElseThrow());
        pikachu.setLevel(5);
        eevee.setLevel(5);
        pcA.set(0, 0, pikachu);
        pcB.set(0, 0, eevee);

        TradeId id = fx.open();
        long rev = fx.service.offerPokemon(fx.idA, id, 1,
                com.pokeemc.trade.service.PokemonLocator.pc(0, 0)).revision();
        rev = fx.service.offerPokemon(fx.idB, id, rev,
                com.pokeemc.trade.service.PokemonLocator.pc(0, 0)).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.tick();

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "PC pokemon trade must commit");
        var partyA = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPartyNow(fx.a);
        var partyB = com.pixelmonmod.pixelmon.api.storage.StorageProxy.getPartyNow(fx.b);
        helper.assertTrue(pcHasSpecies(pcA, "eevee") || hasSpecies(partyA, "eevee"),
                "A receives B's PC Pokemon once");
        helper.assertTrue(pcHasSpecies(pcB, "pikachu") || hasSpecies(partyB, "pikachu"),
                "B receives A's PC Pokemon once");
        helper.assertTrue(!pcHasSpecies(pcA, "pikachu") && !hasSpecies(partyA, "pikachu"),
                "A must not keep the offered Pikachu");
        helper.assertTrue(!pcHasSpecies(pcB, "eevee") && !hasSpecies(partyB, "eevee"),
                "B must not keep the offered Eevee");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void feeCommitChargesPercent(GameTestHelper helper) {
        Fixture fx = Fixture.createWithFee(helper.getLevel(), 5);
        fx.resolver.credit(fx.idA, 100);
        fx.resolver.credit(fx.idB, 200);
        TradeId id = fx.open();
        long rev = fx.service.offerPkm(fx.idA, id, 1, 30).revision();
        rev = fx.service.offerPkm(fx.idB, id, rev, 50).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.tick();

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "fee trade must commit");
        helper.assertTrue(fx.resolver.balance(fx.idA) == 118, "A balance after 5% fee");
        helper.assertTrue(fx.resolver.balance(fx.idB) == 177, "B balance after 5% fee");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void feeHundredPercentAndInsufficientFee(GameTestHelper helper) {
        Fixture rich = Fixture.createWithFee(helper.getLevel(), 100);
        rich.resolver.credit(rich.idA, 100);
        rich.resolver.credit(rich.idB, 100);
        TradeId id = rich.open();
        long rev = rich.service.offerPkm(rich.idA, id, 1, 20).revision();
        rev = rich.service.offerPkm(rich.idB, id, rev, 20).revision();
        rich.service.confirm(rich.idA, id, rev);
        rich.service.confirm(rich.idB, id, rev);
        rich.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        rich.recovery.tick();
        helper.assertTrue(rich.repo.getTrade(id).isEmpty(), "100% fee trade must commit");
        helper.assertTrue(rich.resolver.balance(rich.idA) == 80, "A pays 20 fee on 20 PKM");
        helper.assertTrue(rich.resolver.balance(rich.idB) == 80, "B pays 20 fee on 20 PKM");

        Fixture poor = Fixture.createWithFee(helper.getLevel(), 5);
        poor.resolver.credit(poor.idA, 30);
        poor.resolver.credit(poor.idB, 100);
        TradeId poorId = poor.open();
        long poorRev = poor.service.offerPkm(poor.idA, poorId, 1, 30).revision();
        poorRev = poor.service.offerPkm(poor.idB, poorId, poorRev, 30).revision();
        poor.service.confirm(poor.idA, poorId, poorRev);
        poor.service.confirm(poor.idB, poorId, poorRev);
        poor.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        poor.recovery.tick();
        helper.assertTrue(poor.repo.getTrade(poorId).orElseThrow().status() == TradeStatus.OPEN,
                "insufficient fee must unlock to OPEN");
        helper.assertTrue(poor.resolver.balance(poor.idA) == 0, "A escrow remains, fee not taken");
        helper.assertTrue(poor.resolver.balance(poor.idB) == 70, "B escrow remains, fee not taken");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void cancelRefundsPkmWithoutChargingFee(GameTestHelper helper) {
        Fixture fx = Fixture.createWithFee(helper.getLevel(), 5);
        fx.resolver.credit(fx.idA, 100);
        fx.resolver.credit(fx.idB, 200);
        TradeId id = fx.open();
        long rev = fx.service.offerPkm(fx.idA, id, 1, 30).revision();
        fx.service.offerPkm(fx.idB, id, rev, 50);
        fx.service.cancel(fx.idA, id, fx.service.snapshot(fx.idA).orElseThrow().revision());
        fx.service.claim(fx.idA);
        fx.service.claim(fx.idB);

        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "cancel must close trade");
        helper.assertTrue(fx.resolver.balance(fx.idA) == 100, "A PKM refunded, no fee");
        helper.assertTrue(fx.resolver.balance(fx.idB) == 200, "B PKM refunded, no fee");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void reconnectClaimsInboxAfterDisconnect(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
        TradeId id = fx.open();
        fx.service.offerItem(fx.idA, id, 1, 0, 2);
        fx.resolver.online.remove(fx.idA);
        fx.service.onDisconnect(fx.idA);
        helper.assertTrue(fx.service.pendingInboxCount(fx.idA) > 0
                        || count(fx.a, "minecraft:diamond") == 2,
                "disconnect must keep assets in inbox or return them");
        fx.resolver.online.add(fx.idA);
        fx.service.claim(fx.idA);
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 2, "relogin claim restores diamonds");
        helper.assertTrue(fx.service.pendingInbox(fx.idA).isEmpty(), "inbox empty after claim");
        var client = new com.pokeemc.trade.client.TradeClientState();
        var driver = new com.pokeemc.trade.network.TradePacketDriver(
                fx.service, fx.idA, fx.idB, client, new com.pokeemc.trade.client.TradeClientState());
        driver.requestInbox(fx.idA, client);
        helper.assertTrue(client.inboxLines().isEmpty(), "inbox packet empty after claim");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void restartRecoversLockedTradeWithoutDuplication(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
        fx.b.getInventory().setItem(0, new ItemStack(Items.EMERALD, 2));
        TradeId id = fx.open();
        long rev = fx.service.offerItem(fx.idA, id, 1, 0, 2).revision();
        rev = fx.service.offerItem(fx.idB, id, rev, 0, 2).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        helper.assertTrue(fx.repo.getTrade(id).orElseThrow().status() == TradeStatus.LOCKED, "must lock");

        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.recoverAll();
        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "restart recovery must commit expired lock");
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 2, "B receives diamonds once");
        helper.assertTrue(count(fx.a, "minecraft:emerald") == 2, "A receives emeralds once");
        fx.recovery.recoverAll();
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 2, "second recovery must not duplicate");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void packetDriverCommitsItemTradeOnRealInventories(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
        fx.b.getInventory().setItem(0, new ItemStack(Items.EMERALD, 1));
        var clientA = new com.pokeemc.trade.client.TradeClientState();
        var clientB = new com.pokeemc.trade.client.TradeClientState();
        var driver = new com.pokeemc.trade.network.TradePacketDriver(
                fx.service, fx.idA, fx.idB, clientA, clientB);

        var created = driver.create(fx.idA, fx.idB);
        helper.assertTrue(created.success(), "packet create");
        UUID tradeId = created.tradeId().value();
        helper.assertTrue(driver.accept(fx.idB, tradeId, 0).success(), "packet accept");
        long rev = driver.offerItem(fx.idA, tradeId, 1, 0, 2).revision();
        rev = driver.offerItem(fx.idB, tradeId, rev, 0, 1).revision();
        helper.assertTrue(driver.confirm(fx.idA, tradeId, rev).success(), "A confirm");
        helper.assertTrue(driver.confirm(fx.idB, tradeId, rev).success(), "B confirm");
        helper.assertTrue(clientA.snapshot().orElseThrow().status() == TradeStatus.LOCKED, "A sees lock");
        helper.assertTrue(clientB.snapshot().orElseThrow().status() == TradeStatus.LOCKED, "B sees lock");
        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.tick();
        driver.syncClients();
        helper.assertTrue(!clientA.hasActiveTrade() && !clientB.hasActiveTrade(), "both clients closed");
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 2, "B got diamonds");
        helper.assertTrue(count(fx.a, "minecraft:emerald") == 1, "A got emerald");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 400)
    public static void feeSoakCommitsAndCancelsWithoutDrift(GameTestHelper helper) {
        Fixture fx = Fixture.createWithFee(helper.getLevel(), 5);
        fx.resolver.credit(fx.idA, 1_000);
        fx.resolver.credit(fx.idB, 1_000);
        for (int i = 0; i < 8; i++) {
            TradeId id = fx.open();
            long rev = fx.service.offerPkm(fx.idA, id, 1, 20).revision();
            rev = fx.service.offerPkm(fx.idB, id, rev, 20).revision();
            fx.service.confirm(fx.idA, id, rev);
            fx.service.confirm(fx.idB, id, rev);
            fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
            fx.recovery.tick();
            helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "fee soak commit " + i);
        }
        helper.assertTrue(fx.resolver.balance(fx.idA) == 992, "A paid 8 fees of 1");
        helper.assertTrue(fx.resolver.balance(fx.idB) == 992, "B paid 8 fees of 1");

        TradeId cancelId = fx.open();
        long cancelRev = fx.service.offerPkm(fx.idA, cancelId, 1, 20).revision();
        fx.service.offerPkm(fx.idB, cancelId, cancelRev, 20);
        fx.service.cancel(fx.idA, cancelId, fx.service.snapshot(fx.idA).orElseThrow().revision());
        fx.service.claim(fx.idA);
        fx.service.claim(fx.idB);
        helper.assertTrue(fx.resolver.balance(fx.idA) == 992, "cancel must not charge fee");
        helper.assertTrue(fx.resolver.balance(fx.idB) == 992, "cancel must restore PKM");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void bothDisconnectDuringLockReturnsRealInventoryItems(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 2));
        fx.b.getInventory().setItem(0, new ItemStack(Items.EMERALD, 2));
        TradeId id = fx.open();
        long rev = fx.service.offerItem(fx.idA, id, 1, 0, 2).revision();
        rev = fx.service.offerItem(fx.idB, id, rev, 0, 2).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        fx.resolver.online.remove(fx.idA);
        fx.resolver.online.remove(fx.idB);
        fx.service.onDisconnect(fx.idA);
        fx.service.onDisconnect(fx.idB);
        helper.assertTrue(fx.repo.getTrade(id).isEmpty(), "both disconnect must cancel");
        fx.resolver.online.add(fx.idA);
        fx.resolver.online.add(fx.idB);
        fx.service.claim(fx.idA);
        fx.service.claim(fx.idB);
        helper.assertTrue(count(fx.a, "minecraft:diamond") == 2, "A diamonds returned once");
        helper.assertTrue(count(fx.b, "minecraft:emerald") == 2, "B emeralds returned once");
        helper.assertTrue(count(fx.a, "minecraft:emerald") == 0, "A must not receive B offer");
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 0, "B must not receive A offer");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void fullInventoryLeavesVisibleInbox(GameTestHelper helper) {
        Fixture fx = Fixture.create(helper.getLevel());
        fx.a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 1));
        for (int i = 0; i < fx.b.getInventory().getContainerSize(); i++) {
            fx.b.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        TradeId id = fx.open();
        long rev = fx.service.offerItem(fx.idA, id, 1, 0, 1).revision();
        fx.service.confirm(fx.idA, id, rev);
        fx.service.confirm(fx.idB, id, rev);
        fx.clock.advance(PlayerTrade.LOCK_DURATION_MILLIS + 1);
        fx.recovery.tick();
        fx.service.claim(fx.idB);

        helper.assertTrue(fx.service.pendingInboxCount(fx.idB) > 0, "full inventory must keep inbox");
        helper.assertTrue(!fx.service.pendingInbox(fx.idB).isEmpty(), "inbox list must be visible");
        for (int i = 0; i < fx.b.getInventory().getContainerSize(); i++) {
            fx.b.getInventory().setItem(i, ItemStack.EMPTY);
        }
        fx.service.claim(fx.idB);
        helper.assertTrue(count(fx.b, "minecraft:diamond") == 1, "claim after clearing inventory");
        helper.succeed();
    }

    private static boolean pcHasSpecies(com.pixelmonmod.pixelmon.api.storage.PCStorage pc, String species) {
        for (int box = 0; box < pc.getBoxCount(); box++) {
            var pcBox = pc.getBox(box);
            for (int slot = 0; slot < pcBox.maxSize(); slot++) {
                var pokemon = pcBox.get(slot);
                if (pokemon != null && species.equalsIgnoreCase(pokemon.getSpecies().getName())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasSpecies(com.pixelmonmod.pixelmon.api.storage.PlayerPartyStorage party, String species) {
        for (int i = 0; i < 6; i++) {
            var pokemon = party.get(new com.pixelmonmod.pixelmon.api.storage.StoragePosition(-1, i));
            if (pokemon != null && species.equalsIgnoreCase(pokemon.getSpecies().getName())) {
                return true;
            }
        }
        return false;
    }

    private static int count(FakePlayer player, String itemId) {
        int total = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (!stack.isEmpty()
                    && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(itemId)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static final class Fixture {
        final FakePlayer a;
        final FakePlayer b;
        final UUID idA;
        final UUID idB;
        final MutableClock clock;
        final GameResolver resolver;
        final TradeGameTestSupport.Repo repo;
        final TradeServiceImpl service;
        final TradeRecoveryService recovery;

        private Fixture(FakePlayer a, FakePlayer b, MutableClock clock, GameResolver resolver,
                        TradeGameTestSupport.Repo repo, TradeServiceImpl service,
                        TradeRecoveryService recovery) {
            this.a = a;
            this.b = b;
            this.idA = a.getUUID();
            this.idB = b.getUUID();
            this.clock = clock;
            this.resolver = resolver;
            this.repo = repo;
            this.service = service;
            this.recovery = recovery;
        }

        static Fixture create(ServerLevel level) {
            return create(level, 0);
        }

        static Fixture createWithFee(ServerLevel level, int feePercent) {
            return create(level, feePercent);
        }

        static Fixture createWithPokemon(ServerLevel level) {
            return createWithPokemon(level,
                    UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa3"),
                    UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb4"));
        }

        static Fixture createWithPokemon(ServerLevel level, UUID idA, UUID idB) {
            return create(level, 0, true, idA, idB);
        }

        static Fixture create(ServerLevel level, int feePercent) {
            return create(level, feePercent, false,
                    UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1"),
                    UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbb2"));
        }

        static Fixture create(ServerLevel level, int feePercent, boolean realPokemon, UUID idA, UUID idB) {
            FakePlayer a = FakePlayerFactory.get(level, new GameProfile(idA, "tradeA"));
            FakePlayer b = FakePlayerFactory.get(level, new GameProfile(idB, "tradeB"));
            a.getInventory().clearContent();
            b.getInventory().clearContent();
            MutableClock clock = new MutableClock(1_000_000L);
            GameResolver resolver = new GameResolver(level, a, b, realPokemon);
            TradeGameTestSupport.Repo repo = new TradeGameTestSupport.Repo();
            var feePolicy = feePercent > 0
                    ? new PkmPercentageFeePolicy(resolver.wallet(), repo, feePercent * 100, 0, 0)
                    : new NoFeePolicy();
            TradeServiceImpl service = new TradeServiceImpl(
                    repo, resolver,
                    TradeGameTestSupport.itemPort(),
                    TradeGameTestSupport.pkmPort(),
                    TradeGameTestSupport.pokemonPort(),
                    feePolicy, ThreadChecker.always(), clock,
                    TradeCapabilityService.basic(resolver, repo));
            TradeRecoveryService recovery = new TradeRecoveryService(
                    service, repo, clock, ThreadChecker.always());
            return new Fixture(a, b, clock, resolver, repo, service, recovery);
        }

        TradeId open() {
            TradeId id = service.invite(idA, idB).tradeId();
            service.accept(idB, id, 0);
            return id;
        }
    }

    static final class MutableClock extends Clock {
        private long millis;

        MutableClock(long millis) {
            this.millis = millis;
        }

        void advance(long delta) {
            millis += delta;
        }

        @Override
        public java.time.ZoneId getZone() {
            return java.time.ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public long millis() {
            return millis;
        }

        @Override
        public java.time.Instant instant() {
            return java.time.Instant.ofEpochMilli(millis);
        }
    }

    static final class GameResolver implements PlayerStorageResolver {
        final java.util.Set<UUID> online = new java.util.HashSet<>();
        private final Map<UUID, FakePlayer> players = new HashMap<>();
        private final ServerLevel level;
        private final Map<UUID, Long> balances = new HashMap<>();
        private final boolean realPokemon;

        GameResolver(ServerLevel level, FakePlayer a, FakePlayer b) {
            this(level, a, b, false);
        }

        GameResolver(ServerLevel level, FakePlayer a, FakePlayer b, boolean realPokemon) {
            this.realPokemon = realPokemon;
            this.level = level;
            players.put(a.getUUID(), a);
            players.put(b.getUUID(), b);
            online.add(a.getUUID());
            online.add(b.getUUID());
            balances.put(a.getUUID(), 0L);
            balances.put(b.getUUID(), 0L);
        }

        void credit(UUID playerId, long amount) {
            balances.put(playerId, balances.getOrDefault(playerId, 0L) + amount);
        }

        long balance(UUID playerId) {
            return balances.getOrDefault(playerId, 0L);
        }

        @Override
        public boolean isOnline(UUID playerId) {
            return online.contains(playerId);
        }

        @Override
        public String displayName(UUID playerId) {
            FakePlayer player = players.get(playerId);
            return player == null ? playerId.toString() : player.getGameProfile().getName();
        }

        @Override
        public Collection<UUID> onlinePlayers() {
            return List.copyOf(online);
        }

        @Override
        public PlayerInventoryStore inventory(UUID playerId) {
            return MinecraftPlayerInventoryStore.of(
                    players.get(playerId).getInventory(), level.registryAccess());
        }

        @Override
        public WalletPort wallet() {
            return playerId -> java.util.Optional.of(new WalletAccount() {
                @Override public long balance() { return balances.getOrDefault(playerId, 0L); }
                @Override public boolean debit(long amount) {
                    long current = balance();
                    if (amount <= 0) return true;
                    if (current < amount) return false;
                    balances.put(playerId, current - amount);
                    return true;
                }
                @Override public boolean credit(long amount) {
                    if (amount <= 0) return true;
                    balances.put(playerId, balance() + amount);
                    return true;
                }
                @Override public boolean supportsIdempotency() { return true; }
            });
        }

        @Override
        public PokemonStoragePort pokemonStorage(UUID playerId) {
            FakePlayer player = players.get(playerId);
            if (realPokemon && player != null) {
                return com.pokeemc.trade.asset.MinecraftPokemonStoragePort.of(player);
            }
            return TradeGameTestSupport.emptyPokemon();
        }
    }
}
