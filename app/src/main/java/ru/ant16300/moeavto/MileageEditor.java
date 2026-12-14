package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.widget.*;
import org.json.JSONObject;
import java.time.*;
import java.util.UUID;

final class MileageEditor {
    private final MainActivity activity;
    MileageEditor(MainActivity activity){this.activity=activity;}
    void configure(){
        String car=activity.car().optString("id");
        int existing=MileageRules.index(activity.notebook,car);
        JSONObject old=activity.notebook.optJSONObject(existing);
        int selected=0;
        for(int i=0;i<MileageRules.INTERVALS.length;i++)
            if(old!=null&&old.optInt("mileageDays")==MileageRules.INTERVALS[i])selected=i;
        new AlertDialog.Builder(activity).setTitle("Напоминание о пробеге")
            .setSingleChoiceItems(new String[]{"Выключено","Раз в 7 дней","Раз в 14 дней","Раз в 30 дней","Раз в 60 дней","Раз в 90 дней"},selected,(dialog,choice)->{
                int days=MileageRules.INTERVALS[choice];
                if(activity.persist(()->{
                    int at=MileageRules.index(activity.notebook,car);
                    if(days==0){if(at>=0)activity.notebook.remove(at);return;}
                    JSONObject current=activity.notebook.optJSONObject(at);
                    JSONObject note=new JSONObject().put("kind","mileageReminder").put("car",car)
                        .put("id",current==null?UUID.randomUUID().toString():current.getString("id"))
                        .put("title","Обновить пробег").put("mileageDays",days)
                        .put("mileageAnchor",current!=null&&current.optInt("mileageDays")==days
                            ?current.optLong("mileageAnchor"):System.currentTimeMillis());
                    if(at<0)activity.notebook.put(note);else activity.notebook.put(at,note);
                })){
                    dialog.dismiss();
                    if(days>0&&android.os.Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        !=android.content.pm.PackageManager.PERMISSION_GRANTED)
                        activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},23);
                }
            }).setNegativeButton("Отмена",null).show();
    }
    void reading(int index,String recognized){
        JSONObject vehicle=activity.car();
        if(vehicle==null)return;
        String car=vehicle.optString("id");
        JSONObject old=activity.events.optJSONObject(index);
        if(index>=0&&(!MileageRules.isReading(old)||!car.equals(old.optString("car"))))return;
        LinearLayout form=activity.fields();
        EditText km=activity.field(form,"Пробег, км",true);
        km.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        km.setText(recognized!=null?recognized:Long.toString(old==null?vehicle.optLong("km"):old.optLong("km")));
        if(old==null)km.selectAll();
        else activity.text(form,"Дата показания: "+java.time.Instant.ofEpochMilli(old.optLong("time"))
            .atZone(ZoneId.systemDefault()).toLocalDate().format(ExpiryRules.DATE),14,activity.secondaryColor(),false);
        AlertDialog dialog=activity.editor(old==null?"Обновить пробег":"Исправить показание пробега",form);
        dialog.setOnShowListener(ignored->dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            long value;
            try{
                value=Long.parseLong(km.getText().toString().trim());
                if(value<0||value>1_000_000_000L||(old==null&&value<vehicle.optLong("km")))throw new NumberFormatException();
            }catch(NumberFormatException error){km.setError(old==null?"Укажите пробег не меньше текущего":"Проверьте пробег");return;}
            if(activity.persist(()->{
                long now=System.currentTimeMillis();
                long time=old==null?now:old.optLong("time");
                JSONObject record=MileageRules.reading(old==null?UUID.randomUUID().toString():old.getString("id"),car,value,time);
                if(index<0)activity.events.put(record);else activity.events.put(index,record);
                vehicle.put("km",Math.max(value,vehicle.optLong("km")));
            })){
                dialog.dismiss();
                if(old==null)activity.show();else activity.history();
            }
        }));
        dialog.show();
    }
}
