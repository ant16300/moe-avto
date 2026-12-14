package ru.ant16300.moeavto;

import java.time.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;

public final class ExpiryRulesTest {
 @Test public void derivesReminderFromDocumentAndReschedulesWhenEdited() throws Exception {
  JSONObject note=new JSONObject().put("kind","document").put("id","doc").put("car","a")
      .put("title","ОСАГО").put("field1","31.12.2026").put("expiryLead",7);
  ZoneId zone=ZoneId.of("UTC");
  JSONObject first=ExpiryRules.notification(note,zone);
  assertEquals("doc",first.getString("id"));
  assertEquals(Instant.parse("2026-12-24T09:00:00Z").toEpochMilli(),first.getLong("date"));
  note.put("field1","31.01.2027");
  assertNotEquals(first.getLong("date"),ExpiryRules.notification(note,zone).getLong("date"));
  note.remove("field1");
  assertNull(ExpiryRules.expiry(note));assertNull(ExpiryRules.notification(note,zone));
 }
 @Test public void warrantyAndDocumentRoutesUseOriginalRecord() throws Exception {
  JSONObject car=new JSONObject().put("id","a");
  JSONObject part=new JSONObject().put("kind","part").put("id","part").put("car","a")
      .put("title","Деталь").put("field6","15.12.2026").put("expiryLead",3);
  JSONArray notes=new JSONArray().put(part),cars=new JSONArray().put(car);
  assertEquals(part,ExpiryRules.next(notes,car));
  android.content.Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
  assertArrayEquals(new int[]{0,0},MainActivity.reminderTarget(ReminderReceiver.notificationIntent(ctx,"a","part"),cars,notes));
  part.put("shopping",true);
  assertNull(ExpiryRules.notification(part,ZoneId.of("UTC")));
  assertNull(MainActivity.reminderTarget(ReminderReceiver.notificationIntent(ctx,"a","part"),cars,notes));
  assertNull(ExpiryRules.next(notes,car));
 }
}
