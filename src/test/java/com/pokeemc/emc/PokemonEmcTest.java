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
}
