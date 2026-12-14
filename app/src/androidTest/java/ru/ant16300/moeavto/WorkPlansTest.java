package ru.ant16300.moeavto;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;

public final class WorkPlansTest {
    @Test public void actualWorkMovesOnceAndNeverUsesEstimate() throws Exception {
        JSONObject car=new JSONObject().put("id","a").put("name","Test").put("km",1000);
        JSONObject plan=new JSONObject().put("kind","workPlan").put("id","p").put("car","a")
            .put("title","Тормоза").put("category","Ремонт").put("estimate","9000").put("details","Колодки")
            .put("km",1200).put("notify",true);
        JSONArray cars=new JSONArray().put(car),notes=new JSONArray().put(plan),events=new JSONArray();
        WorkPlans.validate(plan);
        assertEquals(plan,WorkPlans.next(notes,car,0));
        assertTrue(WorkPlans.notifies(plan));
        assertEquals(0,events.length());
        GarageStore.Snapshot decoded=BackupSnapshot.decode(BackupSnapshot.encode(new GarageStore.Snapshot(cars,events,0,"dark",notes)));
        assertEquals("9000",decoded.notebook.getJSONObject(0).getString("estimate"));
        JSONObject actual=new JSONObject().put("id","e").put("car","a").put("type","Ремонт")
            .put("description","Тормоза").put("time",1000).put("km",1100).put("cost",7500);
        WorkPlans.consume(notes,events,car,"p",actual);
        assertEquals(0,notes.length());
        assertEquals(1,events.length());
        assertEquals(7500,events.getJSONObject(0).getInt("cost"));
        assertEquals("p",actual.getString("workPlanId"));
        try{WorkPlans.consume(notes,events,car,"p",actual);fail("Duplicate completion accepted");}
        catch(org.json.JSONException expected){}
        assertEquals(1,events.length());
    }

    @Test public void notificationSelectsExactPlanAndCar() throws Exception {
        JSONObject car=new JSONObject().put("id","a");
        JSONObject plan=new JSONObject().put("kind","workPlan").put("id","p").put("car","a")
            .put("title","Ремонт").put("category","Ремонт").put("notify",true).put("date",1000);
        JSONArray cars=new JSONArray().put(new JSONObject().put("id","b")).put(car),notes=new JSONArray().put(plan);
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertArrayEquals(new int[]{1,0},MainActivity.reminderTarget(ReminderReceiver.notificationIntent(context,"a","p"),cars,notes));
        assertNull(MainActivity.reminderTarget(ReminderReceiver.notificationIntent(context,"b","p"),cars,notes));
        plan.put("notify",false);
        assertNull(MainActivity.reminderTarget(ReminderReceiver.notificationIntent(context,"a","p"),cars,notes));
    }
}
