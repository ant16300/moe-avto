package ru.ant16300.moeavto;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public final class UpgradeSmokeTest {
    @Test public void signedUpdateKeepsLegacyData() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("verifyUpgrade")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(2, context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionCode);
        try (GarageStore store = new GarageStore(context)) {
            GarageStore.Snapshot data = store.load();
            assertEquals(2, data.cars.length());
            assertEquals(1, data.selected);
            assertEquals("ГАЗ", data.cars.getJSONObject(1).getString("name"));
            assertEquals(12220, data.cars.getJSONObject(1).getInt("km"));
            assertEquals("Замена масла", data.events.getJSONObject(0).getString("description"));
        }
    }
}
