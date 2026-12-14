package ru.ant16300.moeavto;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.math.BigDecimal;

final class WorkPlans {
    private WorkPlans() {}
    static boolean isPlan(JSONObject note) {
        return note != null && "workPlan".equals(note.optString("kind"));
    }
    static boolean notifies(JSONObject note) {
        return isPlan(note) && note.optBoolean("notify") && (note.has("date") || note.has("km"));
    }
    static void validate(JSONObject note) throws JSONException {
        if (!isPlan(note) || note.optString("title").trim().isEmpty()
                || note.optString("title").length()>200 || note.optString("details").length()>4000
                || !("ТО".equals(note.optString("category")) || "Ремонт".equals(note.optString("category")))
                || (note.has("date") && note.getLong("date")<0)
                || (note.has("km") && (note.getLong("km")<0 || note.getLong("km")>1_000_000_000L))
                || (note.optBoolean("notify") && !notifies(note)))
            throw new JSONException("Invalid work plan");
        if (note.has("estimate")) {
            try {
                BigDecimal value=new BigDecimal(note.getString("estimate"));
                if(value.signum()<0 || value.precision()>20 || value.scale()>6)throw new NumberFormatException();
            }catch(NumberFormatException error){throw new JSONException("Invalid estimate");}
        }
    }
    static JSONObject next(JSONArray notes,JSONObject car,long now) {
        JSONObject best=null;
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(!isPlan(n)||!car.optString("id").equals(n.optString("car")))continue;
            if(ReminderRules.isDue(n,car,now))return n;
            if(best==null || n.optLong("date",Long.MAX_VALUE)<best.optLong("date",Long.MAX_VALUE)
                || (n.optLong("date",Long.MAX_VALUE)==best.optLong("date",Long.MAX_VALUE)
                 && n.optLong("km",Long.MAX_VALUE)<best.optLong("km",Long.MAX_VALUE)))best=n;
        }
        return best;
    }
    static String detail(JSONObject plan,JSONObject car,long now){
        String deadline=ReminderRules.summary(plan);
        return (ReminderRules.isDue(plan,car,now)?"Пора выполнить · ":"")
            +(deadline.isEmpty()?"Без срока":deadline);
    }
    static int index(JSONArray notes,JSONObject car,String id) {
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(isPlan(n)&&id.equals(n.optString("id"))&&car.optString("id").equals(n.optString("car")))return i;
        }
        return -1;
    }
    // Called inside MainActivity.persist: a single database transaction contains
    // both the actual journal entry and removal of the outstanding work.
    static void consume(JSONArray notes,JSONArray events,JSONObject car,String id,JSONObject actual) throws JSONException {
        int i=index(notes,car,id);
        if(i<0)throw new JSONException("Work plan no longer exists");
        for(int j=0;j<events.length();j++){
            JSONObject e=events.optJSONObject(j);
            if(e!=null&&id.equals(e.optString("workPlanId")))throw new JSONException("Work already completed");
        }
        if(!car.optString("id").equals(actual.optString("car"))
            || !("ТО".equals(actual.optString("type"))||"Ремонт".equals(actual.optString("type")))
            || !Double.isFinite(actual.getDouble("cost")) || actual.getDouble("cost")<0
            || actual.getLong("km")<0 || actual.getLong("time")<0)throw new JSONException("Invalid completed work");
        actual.put("workPlanId",id);
        events.put(actual);
        notes.remove(i);
    }
}
