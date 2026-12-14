package ru.ant16300.moeavto;
import org.json.*;
import org.junit.Test;
import java.time.*;
import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;
public final class MileageRulesTest {
 @Test public void actualReadingsPostponeOnlyOwnReminderAndStayOutOfFuel()throws Exception{
  long start=Instant.parse("2026-12-01T10:00:00Z").toEpochMilli(),now=Instant.parse("2026-12-14T12:00:00Z").toEpochMilli();
  ZoneId zone=ZoneId.of("UTC");
  JSONObject car=new JSONObject().put("id","a").put("name","Test").put("km",1200);
  JSONObject note=new JSONObject().put("kind","mileageReminder").put("id","m").put("car","a")
    .put("title","Обновить пробег").put("mileageDays",7).put("mileageAnchor",start);
  JSONArray events=new JSONArray().put(MileageRules.reading("r1","a",1000,start))
    .put(MileageRules.reading("r2","a",1200,Instant.parse("2026-12-11T10:00:00Z").toEpochMilli()))
    .put(MileageRules.reading("r3","b",9000,now));
  assertEquals(Instant.parse("2026-12-18T09:00:00Z").toEpochMilli(),MileageRules.notification(note,events,now,zone).getLong("date"));
  assertEquals(20,ReminderRules.dailyDistance(events,car,now,zone),0.001);
  assertTrue(FuelStatistics.calculate(events,"a").isEmpty());
  JSONArray cars=new JSONArray().put(car).put(new JSONObject().put("id","b").put("name","Other").put("km",9000)),notes=new JSONArray().put(note);
  GarageStore.Snapshot restored=BackupSnapshot.decode(BackupSnapshot.encode(new GarageStore.Snapshot(cars,events,0,"dark",notes)));
  assertEquals(0,restored.events.getJSONObject(0).getInt("cost"));
  assertEquals(7,restored.notebook.getJSONObject(0).getInt("mileageDays"));
  assertArrayEquals(new int[]{0,0},MainActivity.reminderTarget(ReminderReceiver.notificationIntent(
    InstrumentationRegistry.getInstrumentation().getTargetContext(),"a","m"),cars,notes));
  note.put("mileageDays",0);
  assertNull(MileageRules.notification(note,events,now,zone));
 }
}
