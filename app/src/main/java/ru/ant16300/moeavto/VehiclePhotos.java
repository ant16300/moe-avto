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
    private static final String[] ROOTS={"vehicle-photo-seed","vehicle-photo-library"};
    private VehiclePhotos(){}
    private static List<JSONObject> cached;
    private static final Map<JSONObject,String> LABELS=new IdentityHashMap<>();
    private static final Map<JSONObject,String> NAMES=new IdentityHashMap<>();

    static synchronized List<JSONObject> load(Context context){
        if(cached!=null)return cached;
        Map<String,JSONObject> entries=new LinkedHashMap<>();
        for(String root:ROOTS){
            try{
                JSONArray list=new JSONArray(new String(read(context,root+"/index.json",4*1024*1024),StandardCharsets.UTF_8));
                for(int i=0;i<list.length();i++){
                    JSONObject e=list.optJSONObject(i);
                    if(e==null||!e.optString("file").matches("[A-Za-z0-9_-]+\\.(webp|jpg)")
                        ||e.optString("author").isEmpty()||e.optString("name").isEmpty()
                        ||!e.optString("source").startsWith("https://commons.wikimedia.org/wiki/File:")
                        ||!e.optString("licenseUrl").startsWith("https://creativecommons.org/"))continue;
                    e.put("root",root);
                    entries.putIfAbsent(e.optString("id"),e);
                }
            }catch(IOException|JSONException error){android.util.Log.d("MoeAvto","Photo library: "+root,error);}
        }
        List<JSONObject> result=new ArrayList<>(entries.values());
        result.sort(Comparator.comparing(e->e.optString("name"),String.CASE_INSENSITIVE_ORDER));
        for(JSONObject e:result){
            LABELS.put(e," "+normalize(e.optString("name")+" "+e.optString("brand")+" "+e.optString("aliases"))+" ");
            NAMES.put(e,normalize(e.optString("name")));
        }
        cached=Collections.unmodifiableList(result);
        return cached;
    }

    static JSONObject suggested(List<JSONObject> entries,String model,String year){
        // Never suggest a random model from a make-only or blank query.
        String query=normalize(model);
        if(query.split(" ").length<2)return null;
        // A multi-word make (Land Rover, Alfa Romeo, etc.) is not a model.
        for(JSONObject e:entries){
            String brand=normalize(e.optString("brand"));
            if(!brand.isEmpty()&&query.equals(brand))return null;
        }
        List<JSONObject> found=matching(entries,model,year);
        if(found.isEmpty())return null;
        // Prefer a reviewed lamp layout only among equally ranked model/year matches.
        // Never sacrifice the name or year match for animation.
        JSONObject first=found.get(0);
        String firstName=searchName(first);
        String firstYear=first.optString("year");
        for(JSONObject candidate:found){
            if(firstName.equals(searchName(candidate))&&firstYear.equals(candidate.optString("year"))
                &&!HeadlightPhoto.read(candidate).isEmpty())return candidate;
        }
        return first;
    }

    static Bitmap bitmap(Context context,JSONObject entry){
        try{
            byte[] data=read(context,entry.optString("root")+"/"+entry.optString("file"),360*1024);
            BitmapFactory.Options bounds=new BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(data,0,data.length,bounds);
            if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>1440||bounds.outHeight>1440)return null;
            Bitmap result=BitmapFactory.decodeByteArray(data,0,data.length);
            if(result!=null&&(result.getWidth()>1440||result.getHeight()>1440)){result.recycle();return null;}
            return result;
        }catch(IOException error){return null;}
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
        // Strip Latin accents without changing Cyrillic letters such as й and ё.
        n=Normalizer.normalize(Normalizer.normalize(n,Normalizer.Form.NFD)
            .replaceAll("([a-z])\\p{M}+", "$1"),Normalizer.Form.NFC);
        n=n.replace("лада","lada").replace("ваз","lada")
            .replace("калина","kalina").replace("веста","vesta").replace("гранта","granta")
            .replace("джили","geely").replace("монджаро","monjaro").replace("монжаро","monjaro")
            .replace("тойота","toyota").replace("камри","camry").replace("королла","corolla");
        n=n.replaceAll("[^\\p{L}\\p{N}]+"," ").trim().replaceAll(" +"," ");
        n=n.replaceAll("\\bvaz\\b","lada").replaceAll("\\bkalina ii\\b","kalina 2");
        // Common Russian make names, matched as complete words (never model-number substrings).
        String[][] aliases={{"фольксваген","volkswagen"},{"фольцваген","volkswagen"},{"бмв","bmw"},{"мерседес бенц","mercedes benz"},{"мерседес","mercedes"},{"ауди","audi"},{"шкода","skoda"},{"киа","kia"},{"хендай","hyundai"},{"хёндай","hyundai"},{"хундай","hyundai"},{"хавал","haval"},{"рено","renault"},{"ниссан","nissan"},{"митсубиси","mitsubishi"},{"митсубиши","mitsubishi"},{"шевроле","chevrolet"},{"форд","ford"},{"мазда","mazda"},{"хонда","honda"},{"субару","subaru"},{"сузуки","suzuki"},{"опель","opel"},{"пежо","peugeot"},{"ситроен","citroen"},{"ситроэн","citroen"},{"вольво","volvo"},{"лексус","lexus"},{"чери тигго","chery tiggo"},{"чери","chery"},{"фиат","fiat"},{"дачия","dacia"},{"дасия","dacia"},{"альфа ромео","alfa romeo"},{"сандеро","sandero"},{"степвей","stepway"},{"добло","doblo"},{"альбеа","albea"},{"берлинго","berlingo"},{"ситроен с3","citroen c3"},{"гольф","golf"},{"тигуан","tiguan"},{"поло","polo"},{"солярис","solaris"},{"рио","rio"},{"дастер","duster"},{"логан","logan"},{"октавия","octavia"}};
        String padded=" "+n+" ";
        for(String[] pair:aliases)padded=padded.replace(" "+pair[0]+" "," "+pair[1]+" ");
        return padded.trim();
    }

    private static synchronized String searchLabel(JSONObject e){
        String label=LABELS.get(e);
        return label!=null?label:" "+normalize(e.optString("name")+" "+e.optString("brand")+" "+e.optString("aliases"))+" ";
    }
    private static synchronized String searchName(JSONObject e){
        String name=NAMES.get(e);
        return name!=null?name:normalize(e.optString("name"));
    }
    static List<JSONObject> matching(List<JSONObject> entries,String query){
        String q=normalize(query);
        List<JSONObject> result=new ArrayList<>();
        if(q.isEmpty())return result;
        String[] words=q.split(" ");
        for(JSONObject e:entries){
            String label=searchLabel(e);
            boolean ok=true;
            for(String word:words)if(!label.contains(" "+word+" ")){ok=false;break;}
            if(ok)result.add(e);
        }
        result.sort(Comparator.comparingInt(e->searchName(e).equals(q)?0:1));
        return result;
    }

    // The source year is a hint, not a verified production range.
    static List<JSONObject> matching(List<JSONObject> entries,String query,String year){
        List<JSONObject> result=matching(entries,query);
        if(year==null||!year.matches("[0-9]{4}"))return result;
        int target=Integer.parseInt(year);
        String q=normalize(query);
        result.sort(Comparator.comparingInt((JSONObject e)->searchName(e).equals(q)?0:1)
            .thenComparingInt(e->{
                String y=e.optString("year");
                if(!y.matches("[0-9]{4}"))return 10000;
                int delta=target-Integer.parseInt(y);
                return delta>=0?delta:5000-delta;
            }));
        return result;
    }

    static void choose(MainActivity activity,JSONObject car){
        List<JSONObject> all=load(activity);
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
            visible.clear();visible.addAll(matching(all,search.getText().toString(),car.optString("year")));
            adapter.clear();
            for(JSONObject e:visible){
                String year=e.optString("year");
                adapter.add(e.optString("name")+(year.matches("[0-9]{4}")?" · "+year:""));
            }
            status.setText(visible.isEmpty()?"Совпадений нет. Уточните запрос или добавьте своё фото.":"Найдено: "+visible.size()+" · подтвердите соответствие автомобиля.");
        };
        android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){handler.removeCallbacks(filter);visible.clear();adapter.clear();handler.postDelayed(filter,120);}
            public void afterTextChanged(Editable s){}
        });
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Фотографии автомобилей")
            .setView(form).setNegativeButton("Отмена",null)
            .setNeutralButton("Своё фото",(d,i)->activity.pickPhoto("car",car.optString("id"))).create();
        list.setOnItemClickListener((parent,v,pos,id)->{
            if(pos<visible.size()){JSONObject entry=visible.get(pos);dialog.dismiss();preview(activity,car,entry);}
        });
        dialog.setOnDismissListener(d->handler.removeCallbacks(filter));
        filter.run();dialog.show();
    }

    static void preview(MainActivity activity,JSONObject car,JSONObject entry){
        byte[] bytes;
        try{bytes=read(activity,entry.optString("root")+"/"+entry.optString("file"),360*1024);}
        catch(IOException e){Toast.makeText(activity,"Фото недоступно",Toast.LENGTH_LONG).show();return;}
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        Bitmap bitmap=bounds.outWidth>0&&bounds.outHeight>0&&bounds.outWidth<=1440&&bounds.outHeight<=1440
            ?BitmapFactory.decodeByteArray(bytes,0,bytes.length):null;
        if(bitmap==null||bitmap.getWidth()>1440||bitmap.getHeight()>1440){
            if(bitmap!=null)bitmap.recycle();
            Toast.makeText(activity,"Фото не удалось открыть",Toast.LENGTH_LONG).show();return;
        }
        LinearLayout form=activity.fields();
        ImageView image=new ImageView(activity);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageBitmap(bitmap);
        image.setContentDescription(entry.optString("name"));form.addView(image,new LinearLayout.LayoutParams(-1,activity.dp(210)));
        activity.text(form,"Это именно ваш кузов и поколение? Проверьте фото перед сохранением.",15,activity.foregroundColor(),true);
        TextView credit=activity.text(form,creditText(entry),12,activity.secondaryColor(),false);
        Linkify.addLinks(credit,Linkify.WEB_URLS);
        ScrollView scroll=new ScrollView(activity);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(entry.optString("name")).setView(scroll)
            .setNegativeButton("Назад",(d,i)->choose(activity,car))
            .setPositiveButton("Использовать фото",(d,i)->activity.applyCatalogPhoto(car,entry,Base64.encodeToString(bytes,Base64.NO_WRAP))).create();
        dialog.setOnDismissListener(d->{image.setImageDrawable(null);bitmap.recycle();});
        dialog.show();
    }

    private static String creditText(JSONObject e){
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
