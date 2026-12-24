package com.pokeemc.emc;

import com.mojang.authlib.GameProfile;
import com.pixelmonmod.pixelmon.api.pokemon.Pokemon;
import com.pixelmonmod.pixelmon.api.pokemon.PokemonFactory;
import com.pixelmonmod.pixelmon.api.registries.PixelmonSpecies;
import com.pixelmonmod.pixelmon.api.storage.StoragePosition;
import com.pixelmonmod.pixelmon.api.storage.StorageProxy;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * 在 GameTest 服务器上用真实 Pixelmon 队伍验证出售保护与确认步骤。
 */
@GameTestHolder("poketrade")
@PrefixGameTestTemplate(false)
public class PokemonEmcGameTests {

    private static final String BATCH = "pokemonemc";

    @GameTest(template = "empty", templateNamespace = "poketrade", batch = BATCH, timeoutTicks = 200)
    public static void sellpartyRequiresConfirmAndBlocksLegendary(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(
                UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"), "emcSell"));
        var party = StorageProxy.getPartyNow(player);
        helper.assertTrue(party != null, "Pixelmon party storage must be available");
        Pokemon pikachu = PokemonFactory.create(PixelmonSpecies.PIKACHU.getValue().orElseThrow());
        Pokemon rattata = PokemonFactory.create(PixelmonSpecies.get("rattata").orElseThrow().getValue().orElseThrow());
        Pokemon mewtwo = PokemonFactory.create(PixelmonSpecies.MEWTWO.getValue().orElseThrow());
        pikachu.setLevel(5);
        rattata.setLevel(5);
        mewtwo.setLevel(5);
        party.set(new StoragePosition(-1, 0), pikachu);
        party.set(new StoragePosition(-1, 1), rattata);
        party.set(new StoragePosition(-1, 2), mewtwo);

        var source = player.createCommandSourceStack().withPermission(2);
        var commands = helper.getLevel().getServer().getCommands();
        commands.performPrefixedCommand(source, "poketrade emc sellparty 1");
        helper.assertTrue(party.get(new StoragePosition(-1, 0)) != null, "preview must not remove Pokemon");

        commands.performPrefixedCommand(source, "poketrade emc sellparty 3 confirm");
        helper.assertTrue(party.get(new StoragePosition(-1, 2)) != null, "legendary must stay");

        commands.performPrefixedCommand(source, "poketrade emc sellparty 1 confirm");
        helper.assertTrue(party.get(new StoragePosition(-1, 0)) == null, "confirmed ordinary sale removes Pokemon");
        helper.assertTrue(party.get(new StoragePosition(-1, 1)) != null, "last remaining usable Pokemon stays");
        helper.succeed();
    }
}
