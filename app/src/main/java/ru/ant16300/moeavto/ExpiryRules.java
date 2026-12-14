package ru.ant16300.moeavto;

import java.time.*;
import java.time.format.*;
import java.util.Locale;
import org.json.*;

final class ExpiryRules {
    private ExpiryRules() {}
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.uuuu",Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT);

    static LocalDate expiry(JSONObject note){
        if(note==null)return null;
        String kind=note.optString("kind");
        String key="document".equals(kind)?"field1":"part".equals(kind)?"field6":null;
        if(key==null || ("part".equals(kind)&&note.optBoolean("shopping")))return null;
        try{
            LocalDate date=LocalDate.parse(note.optString(key),DATE);
            return date.getYear()>=1970&&date.getYear()<=9999?date:null;
        }catch(DateTimeException e){return null;}
    }
    static boolean enabled(JSONObject note){
        if(note==null)return false;
        int lead=note.optInt("expiryLead",-1);
        return (lead==0||lead==3||lead==7||lead==14||lead==30)&&expiry(note)!=null;
    }
    // Derive from the original record; no duplicate reminders in storage.
    static JSONObject notification(JSONObject note,ZoneId zone){
        if(!enabled(note))return null;
        LocalDate date=expiry(note);
        try{
            return new JSONObject().put("id",note.getString("id")).put("car",note.getString("car"))
                .put("title",("document".equals(note.optString("kind"))?"Срок документа: ":"Гарантия: ")+note.optString("title"))
                .put("date",date.minusDays(note.optInt("expiryLead")).atTime(9,0).atZone(zone).toInstant().toEpochMilli())
                .put("expirySummary","До "+date.format(DATE));
        }catch(JSONException|DateTimeException e){return null;}
    }
    static JSONObject next(JSONArray notes,JSONObject car){
        JSONObject best=null;LocalDate earliest=null;
        for(int i=0;i<notes.length();i++){
            JSONObject note=notes.optJSONObject(i);
            if(note==null||!car.optString("id").equals(note.optString("car")))continue;
            LocalDate date=expiry(note);
            if(date!=null&&(earliest==null||date.isBefore(earliest))){best=note;earliest=date;}
        }
        return best;
    }
}
