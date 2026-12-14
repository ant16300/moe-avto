package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.Context;
import android.text.util.Linkify;
import android.widget.TextView;
import org.json.*;
import java.util.*;

/** Compatibility and attribution for previously saved images; no photo catalog. */
final class VehiclePhotos {
    static final String CREDIT="photoCredit";
    private VehiclePhotos(){}

    static final String[] BODY_TYPES={"Не указан","Седан","Хэтчбек","Лифтбек","Универсал","Купе","Кабриолет","Кроссовер","Внедорожник","Минивэн","Пикап","Фургон","Грузовик","Автобус","Мотоцикл","Прицеп","Другой"};

    static boolean approvedSource(JSONObject entry){
        if(entry==null)return false;
        String source=entry.optString("sourceType");
        if("generated".equals(source))return true;
        if(!"cc0".equals(source)&&!"public-domain".equals(source)&&!"cc-by".equals(source))return false;
        if(!entry.optBoolean("rightsVerified") ||
            !entry.optString("sourceSha256").matches("[a-f0-9]{64}") ||
            !entry.optString("sourceUrl").startsWith("https://") ||
            entry.optString("rightsEvidence").trim().isEmpty())return false;
        String license=entry.optString("licenseUrl");
        if("cc-by".equals(source)){
            if(!"https://creativecommons.org/licenses/by/4.0/".equals(license)||
                !"CC BY 4.0".equals(entry.optString("license"))||
                !Boolean.TRUE.equals(entry.opt("thirdPartyRightsReviewed")))return false;
            for(String key:new String[]{"author","title","changes","attributionEvidence"})
                if(!(entry.opt(key) instanceof String)||entry.optString(key).trim().isEmpty())return false;
            for(String key:new String[]{"copyrightNotice","attributionNotice","disclaimerNotice","priorChanges"})
                if(entry.has(key)&&!(entry.opt(key) instanceof String))return false;
            return true;
        }
        return "cc0".equals(source)
            ? "https://creativecommons.org/publicdomain/zero/1.0/".equals(license)
            : "https://creativecommons.org/publicdomain/mark/1.0/".equals(license);
    }

    // Display the original attribution of saved legacy photos.
    static String creditText(JSONObject e){
        if("generated".equals(e.optString("sourceType")))
            return e.optString("name")+"\nИзображение создано специально для приложения. Не является фотографией конкретного экземпляра автомобиля.";
        String details=e.optString("title",e.optString("name"))+"\nАвтор: "+e.optString("author")+"\n"+e.optString("license")+" · "+e.optString("licenseUrl")
            +"\nИсточник: "+e.optString("sourceUrl",e.optString("source"))+"\nИзменения: "+e.optString("changes","Уменьшение размера; возможна визуальная подсветка фар.")
            +"\nФото из каталога, не фото конкретного экземпляра автомобиля.";
        for(String key:new String[]{"copyrightNotice","attributionNotice","disclaimerNotice","priorChanges"}){
            String notice=e.optString(key,"").trim();
            if(!notice.isEmpty())details+="\n"+notice;
        }
        return details;
    }

    static List<JSONObject> sourceCredits(List<JSONObject> catalog,JSONArray cars){
        Map<String,JSONObject> credits=new LinkedHashMap<>();
        List<JSONObject> all=new ArrayList<>(catalog);
        for(int i=0;i<cars.length();i++){
            JSONObject car=cars.optJSONObject(i);
            if(car!=null&&car.has(PhotoSupport.KEY)){
                JSONObject credit=car.optJSONObject(CREDIT);
                if(credit!=null)all.add(credit);
            }
        }
        for(JSONObject e:all){
            if(e.optBoolean("fixtureOnly")||"generated".equals(e.optString("sourceType"))||!approvedSource(e))continue;
            String key=e.optString("sourceSha256")+"|"+e.optString("sha256")+"|"+creditText(e);
            credits.putIfAbsent(key,e);
        }
        List<JSONObject> result=new ArrayList<>(credits.values());
        result.sort(Comparator.comparing(e->e.optString("name",e.optString("title")),String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    static void showSources(MainActivity activity,JSONArray cars){
        List<JSONObject> credits=sourceCredits(java.util.Collections.emptyList(),cars);
        if(credits.isEmpty()){
            new AlertDialog.Builder(activity).setTitle("Источники изображений")
                .setMessage("Личные фотографии хранятся на устройстве. Сведений об источниках ранее сохранённых изображений нет.")
                .setPositiveButton("Закрыть",null).show();
            return;
        }
        String[] labels=new String[credits.size()];
        for(int i=0;i<labels.length;i++){
            JSONObject e=credits.get(i);
            labels[i]=e.optString("name",e.optString("title"))+" · "+("black".equals(e.optString("color"))?"Чёрный":"Белый")
                +"\n"+e.optString("author","")+" · "+e.optString("license","");
        }
        new AlertDialog.Builder(activity).setTitle("Источники изображений").setItems(labels,(dialog,i)->showCredit(activity,credits.get(i)))
            .setPositiveButton("Закрыть",null).show();
    }

    static void showCredit(Context context,JSONObject entry){
        AlertDialog dialog=new AlertDialog.Builder(context).setTitle("Автор фотографии и лицензия")
            .setMessage(creditText(entry)).setPositiveButton("Закрыть",null).show();
        TextView text=dialog.findViewById(android.R.id.message);
        if(text!=null){Linkify.addLinks(text,Linkify.WEB_URLS);text.setTextIsSelectable(true);}
    }
}
