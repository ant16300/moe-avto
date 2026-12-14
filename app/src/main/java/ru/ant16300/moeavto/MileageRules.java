package ru.ant16300.moeavto;

import java.time.*;
import org.json.*;

final class MileageRules {
    private MileageRules() {}
    static final int[] INTERVALS={0,7,14,30,60,90};
    static boolean enabled(JSONObject note){
        if(note==null||!"mileageReminder".equals(note.optString("kind"))||note.optLong("mileageAnchor",-1)<0)return false;
        int interval=note.optInt("mileageDays",0);
        for(int days:INTERVALS)if(days>0&&days==interval)return true;
        return false;
    }
    static boolean isReading(JSONObject event){
        return event!=null&&"Пробег".equals(event.optString("type"))&&event.optBoolean("mileageReading");
    }
    static int index(JSONArray notes,String car){
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(n!=null&&"mileageReminder".equals(n.optString("kind"))&&car.equals(n.optString("car")))return i;
        }
        return -1;
    }
    // A real dated reading, including a fuel or service entry, postpones the
    // reminder. Future-dated and unrelated records are never used.
    static JSONObject notification(JSONObject note,JSONArray events,long now,ZoneId zone){
        if(!enabled(note))return null;
        long last=Math.min(now,note.optLong("mileageAnchor"));
        for(int i=0;i<events.length();i++){
            JSONObject e=events.optJSONObject(i);
            if(e==null||!note.optString("car").equals(e.optString("car"))||e.optLong("km",-1)<0)continue;
            long time=e.optLong("time",-1);
            if(time>=0&&time<=now)last=Math.max(last,time);
        }
        try{
            long due=Instant.ofEpochMilli(last).atZone(zone).toLocalDate()
                .plusDays(note.optInt("mileageDays")).atTime(9,0).atZone(zone).toInstant().toEpochMilli();
            return new JSONObject().put("id",note.getString("id")).put("car",note.getString("car"))
                .put("title","Обновить пробег").put("date",due).put("mileageSummary","Укажите текущие показания одометра");
        }catch(JSONException|DateTimeException error){return null;}
    }
    static JSONObject reading(String id,String car,long km,long time)throws JSONException{
        if(id.isEmpty()||car.isEmpty()||km<0||km>1_000_000_000L||time<0)throw new JSONException("Invalid mileage");
        return new JSONObject().put("id",id).put("car",car).put("type","Пробег")
            .put("mileageReading",true).put("km",km).put("time",time).put("cost",0);
    }
}
