package ru.ant16300.moeavto;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class RebootReminderTest {
    @Test public void prepareReminderForSystemReboot() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("prepareReboot")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (GarageStore store = new GarageStore(context)) {
            GarageStore.Snapshot snapshot = store.load();
            JSONObject reminder = new JSONObject().put("id", "ci-reboot").put("kind", "reminder")
                    .put("car", snapshot.cars.getJSONObject(snapshot.selected).getString("id"))
                    .put("title", "Проверка уведомления после перезагрузки")
                    .put("date", System.currentTimeMillis() + 20_000);
            snapshot.notebook.put(reminder);
            store.save(snapshot);
        }
    }
}
