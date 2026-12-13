package ru.ant16300.moeavto;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ModelArtworkGeometryTest {
    @Test public void selectedRussianBodyAndModelAliasesResolveConservatively(){
        assertEquals("hatch",GarageArtwork.selectedBodyId("Хэтчбек"));
        assertEquals("estate",GarageArtwork.selectedBodyId("Универсал"));
        assertEquals("crossover",GarageArtwork.selectedBodyId("Кроссовер"));
        assertEquals("",GarageArtwork.selectedBodyId("Не указан"));
        assertEquals(1,GarageArtwork.modelGeometry("Лада Калина 2",2015,GarageArtwork.selectedBodyId("Хэтчбек")));
        assertEquals(0,GarageArtwork.modelGeometry("Лада Калина 2",2015,GarageArtwork.selectedBodyId("Универсал")));
        assertEquals(2,GarageArtwork.modelGeometry("Джили Монжаро",2023,GarageArtwork.selectedBodyId("Кроссовер")));
        assertEquals(0,GarageArtwork.modelGeometry("Джили Монжаро",2023,GarageArtwork.selectedBodyId("Седан")));
    }

    @Test public void onlyKnownBodyAndGenerationUseSpecificGeometry(){
        assertEquals(1,GarageArtwork.modelGeometry("Lada Kalina 2",2015,"hatch"));
        assertEquals(1,GarageArtwork.modelGeometry("Lada Kalina 2192",2015,""));
        assertEquals(0,GarageArtwork.modelGeometry("Lada Kalina 2",2015,"estate"));
        assertEquals(0,GarageArtwork.modelGeometry("Lada Kalina 2194",2015,"hatch"));
        assertEquals(0,GarageArtwork.modelGeometry("Lada Kalina",2009,"hatch"));
        assertEquals(0,GarageArtwork.modelGeometry("Lada Kalina",2015,""));
        assertEquals(2,GarageArtwork.modelGeometry("Geely Monjaro",2023,"crossover"));
        assertEquals(0,GarageArtwork.modelGeometry("Geely Monjaro",2023,"sedan"));
        assertEquals(0,GarageArtwork.modelGeometry("Geely Monjaro",2026,"crossover"));
        assertEquals(0,GarageArtwork.modelGeometry("Geely Atlas",2023,"crossover"));
        assertEquals(2476f/3893f,GarageArtwork.modelWheelbaseRatio(1),.0001f);
        assertEquals(2845f/4770f,GarageArtwork.modelWheelbaseRatio(2),.0001f);
    }
}
