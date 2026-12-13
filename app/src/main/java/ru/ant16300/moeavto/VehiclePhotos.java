package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.util.Linkify;
import android.util.Base64;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

final class VehiclePhotos {
    static final String CREDIT="photoCredit";
    private static final String[] ROOTS={"vehicle-render-library","vehicle-photo-seed","vehicle-photo-library"};
    private VehiclePhotos(){}

    static List<JSONObject> load(Context context){
        Map<String,JSONObject> entries=new LinkedHashMap<>();
        for(String root:ROOTS){
            try{
                JSONArray list=new JSONArray(new String(read(context,root+"/index.json",4*1024*1024),StandardCharsets.UTF_8));
                for(int i=0;i<list.length();i++){
                    JSONObject e=list.optJSONObject(i);
                    if(e==null||!e.optString("file").matches("[A-Za-z0-9_-]+\\.(webp|jpg)")
                        ||e.optString("name").isEmpty())continue;
                    boolean generated="vehicle-render-library".equals(root);
                    if(generated){
                        // Only reviewed, project-generated images belong in the new library.
                        if(!"generated".equals(e.optString("sourceType"))
                            ||!e.optBoolean("reviewed")||e.optString("generationMethod").isEmpty()
                            ||e.optString("id").isEmpty()||e.optString("brand").isEmpty()
                            ||HeadlightPhoto.read(e).isEmpty())continue;
                    }else if(e.optString("author").isEmpty()
                        ||!e.optString("source").startsWith("https://commons.wikimedia.org/wiki/File:")
                        ||!e.optString("licenseUrl").startsWith("https://creativecommons.org/"))continue;
                    e.put("root",root);
                    entries.putIfAbsent(e.optString("id"),e);
                }
            }catch(IOException|JSONException error){android.util.Log.d("MoeAvto","Photo library: "+root,error);}
        }
        List<JSONObject> result=new ArrayList<>(entries.values());
        result.sort(Comparator.comparing(e->e.optString("name"),String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static byte[] read(Context c,String path,int limit)throws IOException{
        try(InputStream input=c.getAssets().open(path); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int count;
            while((count=input.read(buf))!=-1){
                if(out.size()+count>limit)throw new IOException("Asset exceeds limit");
                out.write(buf,0,count);
            }
            return out.toByteArray();
        }
    }

    static String normalize(String s){
        String n=Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFKC);
        // Fold common Latin brand diacritics without changing Cyrillic letters.
        n=n.replace("š","s").replace("č","c").replace("ë","e").replace("é","e").replace("ö","o").replace("ü","u");
        n=n.replace("лада","lada").replace("ваз","lada")
            .replace("калина","kalina").replace("веста","vesta").replace("гранта","granta")
            .replace("джили","geely").replace("монджаро","monjaro").replace("монжаро","monjaro")
            .replace("тойота","toyota").replace("камри","camry").replace("королла","corolla");
        n=n.replaceAll("[^\\p{L}\\p{N}]+"," ").trim().replaceAll(" +"," ");
        n=n.replaceAll("\\bvaz\\b","lada").replaceAll("\\bkalina ii\\b","kalina 2");
        // Common Russian make names, matched as complete words (never model-number substrings).
        String[][] aliases={{"фольксваген","volkswagen"},{"фольцваген","volkswagen"},{"бмв","bmw"},{"мерседес бенц","mercedes benz"},{"мерседес","mercedes"},{"ауди","audi"},{"шкода","skoda"},{"киа","kia"},{"хендай","hyundai"},{"хёндай","hyundai"},{"хундай","hyundai"},{"хавал","haval"},{"рено","renault"},{"ниссан","nissan"},{"митсубиси","mitsubishi"},{"митсубиши","mitsubishi"},{"шевроле","chevrolet"},{"форд","ford"},{"мазда","mazda"},{"хонда","honda"},{"субару","subaru"},{"сузуки","suzuki"},{"опель","opel"},{"пежо","peugeot"},{"ситроен","citroen"},{"ситроэн","citroen"},{"вольво","volvo"},{"лексус","lexus"},{"чери тигго","chery tiggo"},{"чери","chery"},{"гольф","golf"},{"тигуан","tiguan"},{"поло","polo"},{"солярис","solaris"},{"рио","rio"},{"дастер","duster"},{"логан","logan"},{"октавия","octavia"},{"фокус","focus"},{"мондео","mondeo"},{"фиеста","fiesta"},{"транзит","transit"},{"сивик","civic"},{"цивик","civic"},{"аккорд","accord"},{"кашкай","qashqai"},{"джук","juke"},{"аутлендер","outlander"},{"лансер","lancer"},{"рапид","rapid"},{"суперб","superb"},{"круз","cruze"},{"авео","aveo"},{"лачетти","lacetti"},{"каптива","captiva"},{"сид","ceed"},{"церато","cerato"},{"серато","cerato"},{"спортейдж","sportage"},{"соренто","sorento"},{"селтос","seltos"},{"эльантра","elantra"},{"элантра","elantra"},{"соната","sonata"},{"туссан","tucson"},{"туcсан","tucson"},{"гетц","getz"},{"санта фе","santa fe"},{"рав4","rav4"},{"ленд крузер","land cruiser"},{"ланд крузер","land cruiser"},{"хайлюкс","hilux"},{"пассат","passat"},{"джетта","jetta"},{"туарег","touareg"},{"дачия","dacia"},{"бид","byd"},{"джип","jeep"},{"ленд ровер","land rover"}};
        String padded=" "+n+" ";
        for(String[] pair:aliases)padded=padded.replace(" "+pair[0]+" "," "+pair[1]+" ");
        return padded.trim();
    }

    // Normalize the immutable catalog once per open picker, not on every keystroke.
    private static final class IndexedPhoto {
        final JSONObject entry;
        final String label,name;
        final int year;
        IndexedPhoto(JSONObject entry){
            this.entry=entry;
            name=normalize(entry.optString("name"));
            label=" "+normalize(entry.optString("name")+" "+entry.optString("brand")+" "+entry.optString("aliases"))+" ";
            String y=entry.optString("year");
            year=y.matches("[0-9]{4}")?Integer.parseInt(y):-1;
        }
    }

    private static final class SearchIndex {
        final List<IndexedPhoto> rows=new ArrayList<>();
        SearchIndex(List<JSONObject> entries){
            for(JSONObject entry:entries)rows.add(new IndexedPhoto(entry));
        }
        List<JSONObject> find(String query,String year){
            String q=normalize(query);
            List<JSONObject> result=new ArrayList<>();
            if(q.isEmpty())return result;
            String[] words=q.split(" ");
            int target=year!=null&&year.matches("[0-9]{4}")?Integer.parseInt(year):-1;
            List<IndexedPhoto> found=new ArrayList<>();
            for(IndexedPhoto row:rows){
                boolean ok=true;
                for(String word:words)if(!row.label.contains(" "+word+" ")){ok=false;break;}
                if(ok)found.add(row);
            }
            // Stable ordering: exact model first; year is only a hint, never a proof.
            found.sort(Comparator.comparingInt((IndexedPhoto row)->row.name.equals(q)?0:1)
                .thenComparingInt(row->{
                    if(target<0)return 0;
                    if(row.year<0)return 10000;
                    int delta=target-row.year;
                    return delta>=0?delta:5000-delta;
                }));
            for(IndexedPhoto row:found)result.add(row.entry);
            return result;
        }
    }

    static List<JSONObject> matching(List<JSONObject> entries,String query){
        return new SearchIndex(entries).find(query,null);
    }

    static List<JSONObject> matching(List<JSONObject> entries,String query,String year){
        return new SearchIndex(entries).find(query,year);
    }

    // Preserve compatibility with source-only seed images and older indices.
    static List<JSONObject> forVehicleType(List<JSONObject> entries,String type){
        List<JSONObject> result=new ArrayList<>();
        for(JSONObject entry:entries){
            String category=entry.optString("vehicleType");
            if(category.isEmpty() && "vehicle-photo-seed".equals(entry.optString("root")))category="passenger";
            boolean allowed;
            switch(type){
                case "Легковой": allowed="passenger".equals(category)||"lightCommercial".equals(category);break;
                case "Грузовой": allowed="commercial".equals(category)||"lightCommercial".equals(category);break;
                case "Мотоцикл": allowed="motorcycle".equals(category);break;
                case "Прицеп": allowed="trailer".equals(category);break;
                default: allowed=true;
            }
            if(allowed)result.add(entry);
        }
        return result;
    }

    // Never overwrite a personal photo or silently assume the generation.
    static void offer(MainActivity activity,JSONObject car){
        if(car.has(PhotoSupport.KEY))return;
        List<JSONObject> matches=matching(forVehicleType(load(activity),car.optString("type")),car.optString("name"),car.optString("year"));
        // A make alone is not a model: never interrupt data entry with a
        // broad, potentially misleading photo suggestion.
        String query=normalize(car.optString("name"));
        if(matches.isEmpty() || matches.stream().anyMatch(e->query.equals(normalize(e.optString("brand")))))return;
        new AlertDialog.Builder(activity).setTitle("Фото автомобиля")
            .setMessage("Найдены фотографии вашей модели: "+matches.size()+". Проверьте кузов и поколение.")
            .setPositiveButton("Выбрать фото",(dialog,which)->choose(activity,car))
            .setNeutralButton("Своё фото",(dialog,which)->activity.pickPhoto("car",car.optString("id")))
            .setNegativeButton("Позже",null).show();
    }

    static void choose(MainActivity activity,JSONObject car){
        SearchIndex index=new SearchIndex(forVehicleType(load(activity),car.optString("type")));
        LinearLayout form=activity.fields();
        activity.text(form,"Выбирайте фото с нужным поколением и кузовом. Год автомобиля: "+
            (car.optString("year").isEmpty()?"не указан":car.optString("year"))+".",14,activity.secondaryColor(),false);
        EditText search=activity.field(form,"Марка, модель, поколение",false);
        search.setText(car.optString("name"));
        ListView list=new ListView(activity);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,android.R.layout.simple_list_item_1,new ArrayList<>());
        list.setAdapter(adapter);
        form.addView(list,new LinearLayout.LayoutParams(-1,activity.dp(250)));
        TextView status=activity.text(form,"",13,activity.secondaryColor(),false);
        List<JSONObject> visible=new ArrayList<>();
        Runnable filter=()->{
            visible.clear();visible.addAll(index.find(search.getText().toString(),car.optString("year")));
            // Update the list in one batch, not once for every matching photo.
            adapter.setNotifyOnChange(false);
            adapter.clear();
            for(JSONObject e:visible){
                String year=e.optString("year");
                adapter.add(e.optString("name")+(year.matches("[0-9]{4}")?" · "+year:"")
                    +(HeadlightPhoto.read(e).isEmpty()?"":" · фары готовы"));
            }
            adapter.notifyDataSetChanged();
            status.setText(visible.isEmpty()?"Совпадений нет. Уточните запрос или добавьте своё фото.":"Найдено: "+visible.size()+" · подтвердите соответствие автомобиля.");
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
            public void afterTextChanged(Editable s){}
        });
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Фотографии автомобилей")
            .setView(form).setNegativeButton("Отмена",null)
            .setNeutralButton("Своё фото",(d,i)->activity.pickPhoto("car",car.optString("id"))).create();
        list.setOnItemClickListener((parent,v,pos,id)->{
            if(pos<visible.size()){JSONObject entry=visible.get(pos);dialog.dismiss();preview(activity,car,entry);}
        });
        filter.run();dialog.show();
    }

    private static void preview(MainActivity activity,JSONObject car,JSONObject entry){
        byte[] bytes;
        try{bytes=read(activity,entry.optString("root")+"/"+entry.optString("file"),360*1024);}
        catch(IOException e){Toast.makeText(activity,"Фото недоступно",Toast.LENGTH_LONG).show();return;}
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        if(bitmap==null||bitmap.getWidth()>1440||bitmap.getHeight()>1440){
            if(bitmap!=null)bitmap.recycle();
            Toast.makeText(activity,"Фото не удалось открыть",Toast.LENGTH_LONG).show();return;
        }
        LinearLayout form=activity.fields();
        List<android.graphics.RectF> regions=HeadlightPhoto.read(entry);
        HeadlightPhoto image=new HeadlightPhoto(activity,bitmap,regions,false);
        image.setContentDescription(entry.optString("name"));form.addView(image,new LinearLayout.LayoutParams(-1,activity.dp(210)));
        if(!regions.isEmpty()){
            Button previewLights=new Button(activity);
            previewLights.setText("Проверить мигание фар");
            previewLights.setEnabled(android.animation.ValueAnimator.areAnimatorsEnabled());
            previewLights.setOnClickListener(v->image.preview());
            form.addView(previewLights);
        }else{
            activity.text(form,"Автоматическая разметка фар пока отсутствует. Её можно настроить позже.",13,activity.secondaryColor(),false);
        }
        activity.text(form,"Это именно ваш кузов и поколение? Проверьте фото перед сохранением.",15,activity.foregroundColor(),true);
        if(!"generated".equals(entry.optString("sourceType"))){
            TextView credit=activity.text(form,"Сведения об изображении",12,activity.secondaryColor(),false);
            credit.setOnClickListener(v->showCredit(activity,entry));
        }
        ScrollView scroll=new ScrollView(activity);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(entry.optString("name")).setView(scroll)
            .setNegativeButton("Назад",(d,i)->choose(activity,car))
            .setPositiveButton("Использовать фото",(d,i)->activity.applyCatalogPhoto(car,entry,Base64.encodeToString(bytes,Base64.NO_WRAP))).create();
        dialog.setOnDismissListener(d->{bitmap.recycle();});
        dialog.show();
    }

    private static String creditText(JSONObject e){
        if("generated".equals(e.optString("sourceType")))
            return e.optString("name")+"\nИзображение создано специально для приложения. Не является фотографией конкретного экземпляра автомобиля.";
        return e.optString("title")+"\nАвтор: "+e.optString("author")+"\n"+e.optString("license")+" · "+e.optString("licenseUrl")
            +"\nИсточник: "+e.optString("source")+"\nИзменения: "+e.optString("changes","Уменьшение размера; возможна визуальная подсветка фар.")
            +"\nФото из каталога, не фото конкретного экземпляра автомобиля.";
    }

    static void showCredit(Context context,JSONObject entry){
        AlertDialog dialog=new AlertDialog.Builder(context).setTitle("Автор фотографии и лицензия")
            .setMessage(creditText(entry)).setPositiveButton("Закрыть",null).show();
        TextView text=dialog.findViewById(android.R.id.message);
        if(text!=null){Linkify.addLinks(text,Linkify.WEB_URLS);text.setTextIsSelectable(true);}
    }
}
