package ru.ant16300.moeavto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public final class GarageArtworkTest {
    @Test public void recognizesRussianAndLatinNames() {
        assertEquals(1, GarageArtwork.profile("LADA Vesta", 2021, "Легковой"));
        assertEquals(1, GarageArtwork.profile("Лада Веста", 2021, "Легковой"));
        assertNotEquals(GarageArtwork.profile("LADA Vesta", 2021, "Легковой"),
                GarageArtwork.profile("LADA Vesta", 2024, "Легковой"));
        assertEquals(2, GarageArtwork.profile("Лада Гранта", 2020, "Легковой"));
        assertEquals(3, GarageArtwork.profile("Chevrolet Niva", 2018, "Легковой"));
        assertEquals(0, GarageArtwork.profile("Unknown", 2022, "Легковой"));
        assertEquals(7, GarageArtwork.profile("Unknown", 2022, "Мотоцикл"));
    }
}
