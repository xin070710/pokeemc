package com.pokeemc.emc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PokemonEmcTest {

    @Test
    void higherLevelAndShinyIncreaseValue() {
        long lv1 = PokemonEmc.valueOf(1, false);
        long lv50 = PokemonEmc.valueOf(50, false);
        long shiny = PokemonEmc.valueOf(50, true);
        assertEquals(PokemonEmc.BASE + PokemonEmc.PER_LEVEL, lv1);
        assertTrue(lv50 > lv1);
        assertEquals(lv50 + PokemonEmc.SHINY_BONUS, shiny);
    }

    @Test
    void clampsLevelIntoValidRange() {
        assertEquals(PokemonEmc.valueOf(1, false), PokemonEmc.valueOf(0, false));
        assertEquals(PokemonEmc.valueOf(100, false), PokemonEmc.valueOf(255, false));
    }

    @Test
    void legendaryAndDailyCapAreEnforced() {
        assertTrue(PokemonEmcPolicy.protectedSpecies(true, false, false));
        assertTrue(PokemonEmcPolicy.protectedSpecies(false, true, false));
        assertTrue(PokemonEmcPolicy.protectedSpecies(false, false, true));
        assertTrue(!PokemonEmcPolicy.protectedSpecies(false, false, false));
        assertTrue(PokemonEmcPolicy.withinDailyCap(1000, 500, 5000));
        assertTrue(!PokemonEmcPolicy.withinDailyCap(4800, 500, 5000));
        assertTrue(PokemonEmcPolicy.protectedPokemon(false, false, false, true, false));
        assertTrue(PokemonEmcPolicy.protectedPokemon(false, false, false, false, true));
        assertTrue(PokemonEmcPolicy.withinPerSaleCap(3000, 3000));
        assertTrue(!PokemonEmcPolicy.withinPerSaleCap(3001, 3000));
        assertEquals(1L, PokemonEmcPolicy.saleDay(24_000L));
        assertEquals(PokemonSaleDecision.Reject.PROTECTED, PokemonSaleDecision.evaluate(
                false, true, false, false, false, false, false, 200, 0, 5000, 3000));
        assertEquals(PokemonSaleDecision.Reject.PROTECTED, PokemonSaleDecision.evaluate(
                false, false, false, false, true, false, false, 200, 0, 5000, 3000));
        assertEquals(PokemonSaleDecision.Reject.IN_TRADE, PokemonSaleDecision.evaluate(
                false, false, false, false, false, false, true, 200, 0, 5000, 3000));
        assertEquals(PokemonSaleDecision.Reject.PER_SALE, PokemonSaleDecision.evaluate(
                false, false, false, false, false, false, false, 3001, 0, 5000, 3000));
        assertEquals(PokemonSaleDecision.Reject.DAILY, PokemonSaleDecision.evaluate(
                false, false, false, false, false, false, false, 500, 4800, 5000, 3000));
        assertEquals(PokemonSaleDecision.Reject.NONE, PokemonSaleDecision.evaluate(
                false, false, false, false, false, false, false, 500, 1000, 5000, 3000));
    }
}
