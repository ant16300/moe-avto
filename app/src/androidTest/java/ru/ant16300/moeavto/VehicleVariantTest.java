package ru.ant16300.moeavto;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class VehicleVariantTest {
    private JSONObject variant() throws Exception {
        return new JSONObject().put("brand","Example").put("model","Model")
            .put("name","Example Model II").put("yearFrom",2018).put("yearTo",2022)
            .put("bodyType","Седан").put("generation","II").put("phase","Рестайлинг")
            .put("market","Россия").put("color","white").put("vehicleType","passenger");
    }
    @Test public void exactYearBodyModelAndWhiteArtwork() throws Exception {
        JSONObject e=variant();
        JSONObject car=new JSONObject().put("name","Example Model").put("year","2020").put("bodyType","Седан").put("type","Легковой");
        assertTrue(VehiclePhotos.matchesVariant(e,car));
        assertTrue(VehiclePhotos.matchesVariant(e,car.put("year","2018")));
        assertFalse(VehiclePhotos.matchesVariant(e,car.put("year","2017")));
        assertFalse(VehiclePhotos.matchesVariant(e,car.put("year","2023")));
        car.put("year","2020").put("bodyType","Хэтчбек");
        assertFalse(VehiclePhotos.matchesVariant(e,car));
        car.put("bodyType","Седан").put("name","Example Model III");
        assertFalse(VehiclePhotos.matchesVariant(e,car));
        car.put("name","Example Model").put("year","");
        assertFalse(VehiclePhotos.matchesVariant(e,car));
        car.put("year","2020");
        assertFalse(VehiclePhotos.matchesVariant(e.put("color","black"),car));
        assertTrue(VehiclePhotos.matchesVariant(e.put("color","white"),car));
        assertFalse(VehiclePhotos.matchesVariant(e.put("color","red"),car));
    }
}
