package ru.ant16300.moeavto;

import android.content.Context;
import android.content.Intent;
import android.app.PendingIntent;
import android.app.Instrumentation;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.assertion.ViewAssertions.matches;

public final class ReminderNavigationTest {
 private JSONObject car(String id,String name) throws Exception {
  return new JSONObject().put("id",id).put("name",name).put("type","Легковой").put("km",15000);
 }
 private JSONObject note(String car,String id,String title) throws Exception{
  return new JSONObject().put("id",id).put("car",car).put("kind","reminder").put("title",title).put("km",100000);
 }
 @Test public void onlyUserTimedRemindersRequestExactScheduling() throws Exception {
  JSONObject reminder=note("a","one","Замена масла");
  assertFalse(ReminderReceiver.usesExactTime(reminder));
  reminder.put("date", System.currentTimeMillis()+60000);
  assertTrue(ReminderReceiver.usesExactTime(reminder));
  reminder.put("completed",true);
  assertFalse(ReminderReceiver.usesExactTime(reminder));
  for (String kind : new String[]{"document","workPlan","mileageReminder"}) {
   JSONObject flexible=new JSONObject().put("kind",kind).put("date",System.currentTimeMillis()+60000);
   assertFalse(ReminderReceiver.usesExactTime(flexible));
  }
 }

 @Test public void intentsAreUniqueAndResolveByStableIds() throws Exception {
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
  JSONArray cars=new JSONArray().put(car("a","A")).put(car("b","B"));
  JSONArray notes=new JSONArray().put(note("a","one","Oil")).put(note("b","two","Tyres"));
  Intent a=ReminderReceiver.notificationIntent(c,"a","one"),b=ReminderReceiver.notificationIntent(c,"b","two");
  assertFalse(a.filterEquals(b));
  PendingIntent p=PendingIntent.getActivity(c,2,a,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  PendingIntent q=PendingIntent.getActivity(c,2,b,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  try{assertNotEquals(p,q);}finally{p.cancel();q.cancel();}
  assertArrayEquals(new int[]{0,0},MainActivity.reminderTarget(a,cars,notes));
  assertArrayEquals(new int[]{1,1},MainActivity.reminderTarget(b,cars,notes));
  assertNull(MainActivity.reminderTarget(ReminderReceiver.notificationIntent(c,"a","two"),cars,notes));
  notes.remove(1);
  assertNull(MainActivity.reminderTarget(b,cars,notes));
 }
 @Test public void notificationsUseBrandedIconAndExactUniqueTargets() throws Exception {
  Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
  JSONObject a=car("a","A"),b=car("b","B");
  android.app.Notification first=ReminderReceiver.buildNotification(c,a,note("a","one","Проверка масла"),"100000 км");
  android.app.Notification second=ReminderReceiver.buildNotification(c,b,note("b","two","Проверка шин"),"100000 км");
  try {
   assertNotNull(first.getSmallIcon());
   assertNotNull(second.getSmallIcon());
   if(android.os.Build.VERSION.SDK_INT>=28){
    assertEquals(R.drawable.ic_reminder,first.getSmallIcon().getResId());
    assertEquals(R.drawable.ic_reminder,second.getSmallIcon().getResId());
   }
   assertEquals("Проверка масла",first.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString());
   assertEquals("B · 100000 км",second.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString());
   assertNotEquals(first.contentIntent,second.contentIntent);
   assertEquals(PendingIntent.getActivity(c,2,ReminderReceiver.notificationIntent(c,"a","one"),
       PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE),first.contentIntent);
   assertEquals(PendingIntent.getActivity(c,2,ReminderReceiver.notificationIntent(c,"b","two"),
       PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE),second.contentIntent);
   assertEquals(android.app.Notification.VISIBILITY_PRIVATE,first.visibility);
  } finally {first.contentIntent.cancel();second.contentIntent.cancel();}
 }
 @Test public void opensCorrectReminderOnColdAndWarmLaunch() throws Exception {
  Instrumentation ins=InstrumentationRegistry.getInstrumentation();Context c=ins.getTargetContext();
  GarageStore.Snapshot previous;
  try(GarageStore store=new GarageStore(c)){
   previous=store.load();
   store.save(new GarageStore.Snapshot(new JSONArray().put(car("a","Test A")).put(car("b","Test B")),new JSONArray(),0,"dark",
      new JSONArray().put(note("a","one","Проверка масла")).put(note("b","two","Проверка шин"))));
  }
  MainActivity activity=null;
  try {
   activity=(MainActivity)ins.startActivitySync(ReminderReceiver.notificationIntent(c,"b","two"));
   ins.waitForIdleSync();
   onView(withText("Отметить выполненным")).check(matches(isDisplayed()));
   final MainActivity current=activity;
   assertEquals("b",current.car().getString("id"));
   onView(withText("Проверка шин")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check(matches(isDisplayed()));
   androidx.test.espresso.Espresso.pressBack();
   ins.runOnMainSync(()->current.onNewIntent(ReminderReceiver.notificationIntent(c,"a","one")));
   ins.waitForIdleSync();
   assertEquals("a",current.car().getString("id"));
   onView(withText("Проверка масла")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).check(matches(isDisplayed()));
   onView(withText("Отметить выполненным")).check(matches(isDisplayed()));
  }finally{
   if(activity!=null){final MainActivity current=activity;ins.runOnMainSync(current::finish);}
   ins.waitForIdleSync();
   try(GarageStore store=new GarageStore(c)){store.save(previous);}
  }
 }
}
