package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.*;
import org.json.JSONObject;
import java.time.*;
import java.util.UUID;

final class WorkPlanEditor {
    private final MainActivity activity;
    WorkPlanEditor(MainActivity activity){this.activity=activity;}
    void render(){
        activity.button("Запланировать работу",()->edit(null));
        activity.label("Сметы не входят в фактические расходы.",14);
        boolean found=false;
        for(int i=0;i<activity.notebook.length();i++){
            JSONObject note=activity.notebook.optJSONObject(i);
            if(!WorkPlans.isPlan(note)||!activity.car().optString("id").equals(note.optString("car")))continue;
            found=true;
            String id=note.optString("id");
            String detail=WorkPlans.detail(note,activity.car(),System.currentTimeMillis());
            if(note.has("estimate"))detail+=" · Смета "+activity.number(note.optDouble("estimate"))+" ₽";
            activity.button(note.optString("title")+"\n"+detail,()->actions(id));
        }
        if(!found)activity.label("Предстоящих работ пока нет",17);
    }
    void actions(String id){
        int index=WorkPlans.index(activity.notebook,activity.car(),id);
        if(index<0)return;
        JSONObject note=activity.notebook.optJSONObject(index);
        String[] options={"Записать выполнение","Редактировать / перенести","Отменить работу"};
        new AlertDialog.Builder(activity).setTitle(note.optString("title")).setItems(options,(dialog,choice)->{
            if(choice==0)activity.finishPlan(note);
            else if(choice==1)edit(id);
            else new AlertDialog.Builder(activity).setTitle("Отменить запланированную работу?")
                .setMessage("Она не будет записана в расходы.").setNegativeButton("Назад",null)
                .setPositiveButton("Отменить работу",(d,w)->{
                    if(activity.persist(()->{
                        int at=WorkPlans.index(activity.notebook,activity.car(),id);
                        if(at<0)throw new IllegalStateException("Plan missing");
                        activity.notebook.remove(at);
                    }))activity.plans();
                }).show();
        }).show();
    }
    private void edit(String id){
        int index=id==null?-1:WorkPlans.index(activity.notebook,activity.car(),id);
        if(id!=null&&index<0)return;
        JSONObject old=index<0?new JSONObject():activity.notebook.optJSONObject(index);
        LinearLayout form=activity.fields();
        EditText title=activity.field(form,"Название работы",false);
        Spinner category=new Spinner(activity);
        category.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"ТО","Ремонт"}));
        form.addView(category);
        EditText date=activity.field(form,"Дата и время (необязательно), ДД.ММ.ГГГГ ЧЧ:ММ",false);
        EditText km=activity.field(form,"Пробег (необязательно), км",true);
        km.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText details=activity.field(form,"Детали и список запчастей",false);
        details.setSingleLine(false);details.setMaxLines(5);
        EditText estimate=activity.field(form,"Смета, ₽ (необязательно)",true);
        CheckBox notify=new CheckBox(activity);
        notify.setText("Напомнить по сроку или пробегу");
        form.addView(notify);
        title.setText(old.optString("title"));
        category.setSelection("Ремонт".equals(old.optString("category"))?1:0);
        if(old.has("date"))date.setText(Instant.ofEpochMilli(old.optLong("date")).atZone(ZoneId.systemDefault()).format(ReminderRules.DATE));
        km.setText(old.optString("km"));details.setText(old.optString("details"));estimate.setText(old.optString("estimate"));
        notify.setChecked(old.optBoolean("notify"));
        AlertDialog dialog=activity.editor(id==null?"Предстоящая работа":"Редактировать работу",form);
        dialog.setOnShowListener(ignored->dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=title.getText().toString().trim();
            if(name.isEmpty()||name.length()>200){title.setError("Укажите название до 200 символов");return;}
            if(details.length()>4000){details.setError("До 4000 символов");return;}
            long due=-1,odometer=-1;
            try{
                if(date.length()>0){
                    LocalDateTime value=LocalDateTime.parse(date.getText().toString().trim(),ReminderRules.DATE);
                    if(value.getYear()<2000||value.getYear()>9999)throw new DateTimeException("Invalid year");
                    due=value.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                }
            }catch(DateTimeException e){date.setError("Проверьте дату и время");return;}
            try{
                if(km.length()>0){odometer=Long.parseLong(km.getText().toString().trim());if(odometer<0||odometer>1_000_000_000L)throw new NumberFormatException();}
            }catch(NumberFormatException e){km.setError("Проверьте пробег");return;}
            String sum=null;
            try{if(estimate.length()>0)sum=activity.asDecimal(estimate).stripTrailingZeros().toPlainString();}
            catch(NumberFormatException e){estimate.setError("Проверьте смету");return;}
            if(notify.isChecked()&&due<0&&odometer<0){date.setError("Укажите срок или пробег");return;}
            final long when=due,atKm=odometer;final String budget=sum;
            if(activity.persist(()->{
                JSONObject plan=new JSONObject().put("kind","workPlan").put("id",id==null?UUID.randomUUID().toString():id)
                    .put("car",activity.car().optString("id")).put("title",name)
                    .put("category",category.getSelectedItem().toString()).put("details",details.getText().toString().trim())
                    .put("notify",notify.isChecked());
                if(when>=0)plan.put("date",when);
                if(atKm>=0)plan.put("km",atKm);
                if(budget!=null)plan.put("estimate",budget);
                WorkPlans.validate(plan);
                if(id==null)activity.notebook.put(plan);
                else{
                    int current=WorkPlans.index(activity.notebook,activity.car(),id);
                    if(current<0)throw new IllegalStateException("Plan missing");
                    activity.notebook.put(current,plan);
                }
            })){
                dialog.dismiss();activity.plans();
                if(notify.isChecked()&&Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                    activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},23);
            }
        }));
        dialog.show();
    }
}
