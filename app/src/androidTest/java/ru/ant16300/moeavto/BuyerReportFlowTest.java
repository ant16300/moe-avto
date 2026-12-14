package ru.ant16300.moeavto;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.widget.CheckBox;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import androidx.test.platform.app.InstrumentationRegistry;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;

public final class BuyerReportFlowTest {
 @Test public void choicesRemainLegibleAndSurvivePreviewInBothThemes() throws Exception {
    Instrumentation ins=InstrumentationRegistry.getInstrumentation();
    Context context=ins.getTargetContext();
    GarageStore.Snapshot previous;
    try(GarageStore store=new GarageStore(context)){previous=store.load();}
    MainActivity activity=null;
    try{
      for(String theme:new String[]{"dark","light"}){
        JSONArray cars=new JSONArray().put(new JSONObject().put("id","a").put("name","Test vehicle").put("km",34567));
        JSONArray events=new JSONArray().put(new JSONObject().put("id","e").put("car","a")
          .put("type","ТО").put("description","Test maintenance").put("cost",1250).put("km",34000).put("time",1796112000000L));
        try(GarageStore store=new GarageStore(context)){store.save(new GarageStore.Snapshot(cars,events,0,theme,new JSONArray()));}
        activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        MainActivity current=activity;
        ins.runOnMainSync(()->current.chooseBuyerFields(VehicleReport.BuyerFields.defaults(),"a"));
        onView(withText("Пробег")).inRoot(isDialog()).check(matches(isChecked()));
        onView(withText("Название автомобиля")).inRoot(isDialog()).check(matches(not(isChecked())));
        int[] colors=new int[2];
        onView(withText("Пробег")).inRoot(isDialog()).check((view,error)->{
           if(error!=null)throw error;
           CheckBox c=(CheckBox)view;
           colors[0]=c.getCurrentTextColor();
           assertEquals(0,c.getPaintFlags()&Paint.STRIKE_THRU_TEXT_FLAG);
        });
        onView(withText("Название автомобиля")).inRoot(isDialog()).perform(scrollTo(),click());
        onView(withText("Название автомобиля")).inRoot(isDialog()).check(matches(isChecked()));
        onView(withText("Название автомобиля")).inRoot(isDialog()).check((view,error)->{
           if(error!=null)throw error;
           CheckBox c=(CheckBox)view;
           colors[1]=c.getCurrentTextColor();
           assertEquals(0,c.getPaintFlags()&Paint.STRIKE_THRU_TEXT_FLAG);
        });
        assertEquals(colors[0],colors[1]);
        onView(withText("Пробег")).inRoot(isDialog()).perform(scrollTo(),click());
        onView(withText("Пробег")).inRoot(isDialog()).check(matches(not(isChecked())));
        onView(withText("Просмотр")).inRoot(isDialog()).perform(click());
        onView(withText(containsString("Test vehicle"))).inRoot(isDialog()).check(matches(isDisplayed()));
        onView(withText("Изменить состав")).inRoot(isDialog()).perform(scrollTo(),click());
        onView(withText("Название автомобиля")).inRoot(isDialog()).check(matches(isChecked()));
        onView(withText("Пробег")).inRoot(isDialog()).check(matches(not(isChecked())));
        onView(withText("Отмена")).inRoot(isDialog()).perform(click());
        ins.runOnMainSync(current::finish);
        ins.waitForIdleSync();activity=null;
      }
    }finally{
      if(activity!=null){MainActivity closing=activity;ins.runOnMainSync(closing::finish);ins.waitForIdleSync();}
      try(GarageStore store=new GarageStore(context)){store.save(previous);}
    }
 }
}
