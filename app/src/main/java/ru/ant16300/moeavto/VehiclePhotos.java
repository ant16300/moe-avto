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
    private static final String[] ROOTS={"vehicle-render-library"};
    private VehiclePhotos(){}
    private static final String[][] ALIASES={{"фольксваген","volkswagen"},{"фольцваген","volkswagen"},{"бмв","bmw"},{"мерседес бенц","mercedes benz"},{"мерседес","mercedes"},{"ауди","audi"},{"шкода","skoda"},{"киа","kia"},{"хендай","hyundai"},{"хёндай","hyundai"},{"хундай","hyundai"},{"хавал","haval"},{"рено","renault"},{"ниссан","nissan"},{"митсубиси","mitsubishi"},{"митсубиши","mitsubishi"},{"шевроле","chevrolet"},{"форд","ford"},{"мазда","mazda"},{"хонда","honda"},{"субару","subaru"},{"сузуки","suzuki"},{"опель","opel"},{"пежо","peugeot"},{"ситроен","citroen"},{"ситроэн","citroen"},{"вольво","volvo"},{"лексус","lexus"},{"чери тигго","chery tiggo"},{"чери","chery"},{"гольф","golf"},{"тигуан","tiguan"},{"поло","polo"},{"солярис","solaris"},{"рио","rio"},{"дастер","duster"},{"логан","logan"},{"октавия","octavia"},{"фокус","focus"},{"мондео","mondeo"},{"фиеста","fiesta"},{"транзит","transit"},{"сивик","civic"},{"цивик","civic"},{"аккорд","accord"},{"кашкай","qashqai"},{"джук","juke"},{"аутлендер","outlander"},{"лансер","lancer"},{"рапид","rapid"},{"суперб","superb"},{"круз","cruze"},{"авео","aveo"},{"лачетти","lacetti"},{"каптива","captiva"},{"сид","ceed"},{"церато","cerato"},{"серато","cerato"},{"спортейдж","sportage"},{"соренто","sorento"},{"селтос","seltos"},{"эльантра","elantra"},{"элантра","elantra"},{"соната","sonata"},{"туссан","tucson"},{"туcсан","tucson"},{"гетц","getz"},{"санта фе","santa fe"},{"рав4","rav4"},{"ленд крузер","land cruiser"},{"ланд крузер","land cruiser"},{"хайлюкс","hilux"},{"пассат","passat"},{"джетта","jetta"},{"туарег","touareg"},{"дачия","dacia"},{"бид","byd"},{"джип","jeep"},{"ленд ровер","land rover"},{"кодиак","kodiaq"},{"фабия","fabia"},{"альмера","almera"},{"паджеро","pajero"},{"аурис","auris"},{"авенсис","avensis"},{"ярис","yaris"},{"оптима","optima"},{"кулрей","coolray"},{"кулрэй","coolray"},{"каптур","kaptur"},{"аркана","arkana"},{"меган","megane"},{"нива","niva"},{"приора","priora"},{"ларгус","largus"},{"самара","samara"},{"икс рей","xray"},{"икс трейл","x trail"},{"крета","creta"},{"к5","k5"},{"кросс","cross"}};
    private static final String[][] BASE_ALIASES={
        {"лада","lada"},{"ваз","lada"},{"калина","kalina"},{"веста","vesta"},{"гранта","granta"},
        {"джили","geely"},{"монджаро","monjaro"},{"монжаро","monjaro"},{"тойота","toyota"},
        {"камри","camry"},{"королла","corolla"}
    };

    static List<JSONObject> load(Context context){
        Map<String,JSONObject> entries=new LinkedHashMap<>();
        for(String root:ROOTS){
            try{
                JSONArray list=new JSONArray(new String(read(context,root+"/index.json",4*1024*1024),StandardCharsets.UTF_8));
                for(int i=0;i<list.length();i++){
                    JSONObject e=list.optJSONObject(i);
                    if(e==null||!e.optString("file").matches("[A-Za-z0-9_-]+\\.(webp|jpg)")
                        ||e.optString("name").isEmpty())continue;
                    if(e.optBoolean("fixtureOnly") &&
                        (context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0)continue;
                    if(!approvedSource(e)
                        ||!e.optBoolean("reviewed")||e.optString("generationMethod").isEmpty()
                        ||e.optString("id").isEmpty()||e.optString("brand").isEmpty()
                        ||!validVariant(e)||HeadlightPhoto.read(e).isEmpty())continue;
                    e.put("root",root);
                    entries.putIfAbsent(e.optString("id"),e);
                }
            }catch(IOException|JSONException error){android.util.Log.d("MoeAvto","Photo library: "+root,error);}
        }
        List<JSONObject> result=new ArrayList<>(entries.values());
        result.sort(Comparator.comparing(e->e.optString("name"),String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    static byte[] read(Context c,String path,int limit)throws IOException{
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
        String padded=" "+n+" ";
        for(String[] pair:ALIASES)padded=padded.replace(" "+pair[0]+" "," "+pair[1]+" ");
        return padded.trim();
    }

    // Fuzzy suggestions are separate from exact vehicle matching and saving.
    private static String phonetic(String text){return transliterate(normalize(text));}

    private static String transliterate(String text){
        StringBuilder out=new StringBuilder();
        String russian="абвгдежзийклмнопрстуфхцчшщъыьэюяё";
        String[] latin={"a","b","v","g","d","e","zh","z","i","i","k","l","m","n","o","p","r","s","t","u","f","h","ts","ch","sh","shch","","y","","e","yu","ya","e"};
        for(char c:text.toCharArray()){
            int i=russian.indexOf(c);
            if(i>=0)out.append(latin[i]);else out.append(c);
        }
        return out.toString();
    }

    private static boolean oneEdit(String a,String b){
        if(Math.abs(a.length()-b.length())>1)return false;
        int i=0,j=0,edits=0;
        while(i<a.length()&&j<b.length()){
            if(a.charAt(i)==b.charAt(j)){i++;j++;continue;}
            if(++edits>1)return false;
            if(a.length()>b.length())i++;
            else if(a.length()<b.length())j++;
            else {i++;j++;}
        }
        return edits+(a.length()-i)+(b.length()-j)<=1;
    }

    private static String[] suggestionWords(String label){
        String canonical=" "+normalize(label)+" ";
        Set<String> words=new LinkedHashSet<>(Arrays.asList(transliterate(canonical.trim()).split(" +")));
        // Index common Russian spellings alongside official Latin names.
        // Partial input ("кам", "шко") is then matched without guessing.
        for(String[][] aliases:new String[][][]{BASE_ALIASES,ALIASES})
            for(String[] pair:aliases)
                if(canonical.contains(" "+pair[1]+" "))
                    Collections.addAll(words,transliterate(pair[0]).split(" +"));
        return words.toArray(new String[0]);
    }

    private static boolean lettersOnly(String word){
        if(word.isEmpty())return false;
        for(int i=0;i<word.length();i++)
            if(word.charAt(i)<'a'||word.charAt(i)>'z')return false;
        return true;
    }

    private static int suggestionScore(String[] query,String[] words){
        int score=0;
        for(String q:query){
            int best=100;
            for(String w:words){
                if(w.equals(q))best=0;
                else if(w.startsWith(q))best=Math.min(best,1);
                else if(q.length()>=4 && lettersOnly(q) && lettersOnly(w) &&
                        oneEdit(q,w))best=Math.min(best,4);
            }
            if(best==100)return -1;
            score+=best;
        }
        return score;
    }

    static final class SuggestionIndex<T> {
        private final List<T> items;
        private final List<String[]> words=new ArrayList<>();
        SuggestionIndex(List<T> items,java.util.function.Function<T,String> label){
            this.items=new ArrayList<>(items);
            for(T item:items)words.add(suggestionWords(label.apply(item)));
        }
        List<T> find(String query,int limit){
            String normalized=phonetic(query).trim();
            List<T> result=new ArrayList<>();
            if(normalized.isEmpty()||limit<=0)return result;
            String[] parts=normalized.split(" +");
            List<int[]> ranked=new ArrayList<>();
            for(int i=0;i<items.size();i++){
                int score=suggestionScore(parts,words.get(i));
                if(score>=0)ranked.add(new int[]{i,score});
            }
            ranked.sort(Comparator.comparingInt(a->a[1]));
            for(int i=0;i<Math.min(limit,ranked.size());i++)result.add(items.get(ranked.get(i)[0]));
            return result;
        }
    }

    static List<String> suggestNames(List<String> names,String query){
        return new SuggestionIndex<String>(names,n->n).find(query,40);
    }

    // Normalize the immutable catalog once per open picker, not on every keystroke.
    private static final class IndexedPhoto {
        final JSONObject entry;
        final String label,name;
        final int yearFrom,yearTo;
        IndexedPhoto(JSONObject entry){
            this.entry=entry;
            name=normalize(entry.optString("name"));
            label=" "+normalize(entry.optString("name")+" "+entry.optString("brand")+" "+entry.optString("model")+" "+entry.optString("aliases")+" "+entry.optString("modelAliases")+" "+entry.optString("generation")+" "+entry.optString("bodyType")+" "+entry.optString("phase")+" "+entry.optString("market"))+" ";
            String y=entry.optString("year");
            int legacy=y.matches("[0-9]{4}")?Integer.parseInt(y):-1;
            int from=entry.optInt("yearFrom",legacy),to=entry.optInt("yearTo",legacy);
            yearFrom=from>=1886&&to>=from?from:-1;
            yearTo=yearFrom>=0?to:-1;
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
                    if(row.yearFrom<0)return 10000;
                    if(target>=row.yearFrom&&target<=row.yearTo)return 0;
                    return 1+(target<row.yearFrom?row.yearFrom-target:target-row.yearTo);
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

    // Year ranges describe the actual body/facelift production period, not the
    // first year of the model name. Overlapping ranges remain separate choices.
    static final String[] BODY_TYPES={"Не указан","Седан","Хэтчбек","Лифтбек","Универсал","Купе","Кабриолет","Кроссовер","Внедорожник","Минивэн","Пикап","Фургон","Грузовик","Автобус","Мотоцикл","Прицеп","Другой"};

    static boolean approvedSource(JSONObject entry){
        if(entry==null)return false;
        String source=entry.optString("sourceType");
        if("generated".equals(source))return true;
        if(!"cc0".equals(source)&&!"public-domain".equals(source))return false;
        if(!entry.optBoolean("rightsVerified") ||
            !entry.optString("sourceSha256").matches("[a-f0-9]{64}") ||
            !entry.optString("sourceUrl").startsWith("https://") ||
            entry.optString("rightsEvidence").trim().isEmpty())return false;
        String license=entry.optString("licenseUrl");
        return "cc0".equals(source)
            ? "https://creativecommons.org/publicdomain/zero/1.0/".equals(license)
            : "https://creativecommons.org/publicdomain/mark/1.0/".equals(license);
    }

    static boolean validVariant(JSONObject entry){
        int from=entry.optInt("yearFrom",-1),to=entry.optInt("yearTo",-1);
        String body=entry.optString("bodyType");
        return "white".equals(entry.optString("color")) &&
            from>=1886 && to>=from && to<=java.time.Year.now().getValue()+1 &&
            !entry.optString("model").trim().isEmpty() &&
            !entry.optString("generation").trim().isEmpty() &&
            !entry.optString("phase").trim().isEmpty() &&
            !entry.optString("market").trim().isEmpty() &&
            !body.equals(BODY_TYPES[0]) && Arrays.asList(BODY_TYPES).contains(body);
    }

    static boolean matchesVariant(JSONObject entry,JSONObject car){
        if(!validVariant(entry))return false;
        String year=car.optString("year");
        if(!year.matches("[0-9]{4}"))return false;
        int y=Integer.parseInt(year);
        if(y<entry.optInt("yearFrom")||y>entry.optInt("yearTo"))return false;
        String body=car.optString("bodyType");
        if(!body.isEmpty()&&!body.equals(BODY_TYPES[0])&&!body.equals(entry.optString("bodyType")))return false;
        String q=normalize(car.optString("name"));
        if(q.isEmpty())return false;
        if(q.equals(normalize(entry.optString("brand")+" "+entry.optString("model"))) ||
            q.equals(normalize(entry.optString("name"))))return true;
        JSONArray aliases=entry.optJSONArray("modelAliases");
        if(aliases!=null)for(int i=0;i<aliases.length();i++)
            if(q.equals(normalize(aliases.optString(i))))return true;
        return false;
    }

    static List<JSONObject> variantsFor(List<JSONObject> entries,JSONObject car){
        List<JSONObject> result=new ArrayList<>();
        for(JSONObject e:forVehicleType(entries,car.optString("type")))
            if(matchesVariant(e,car))result.add(e);
        return result;
    }

    static String variantLabel(JSONObject e){
        return e.optString("name")+" · "+e.optString("bodyType")+"\n"+
            e.optInt("yearFrom")+"–"+e.optInt("yearTo")+" · "+e.optString("generation")+
            " · "+e.optString("phase")+" · "+e.optString("market");
    }

    // Never overwrite a personal photo or silently assume the generation.
    static void offer(MainActivity activity,JSONObject car){
        if(car.has(PhotoSupport.KEY))return;
        List<JSONObject> matches=variantsFor(load(activity),car);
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
        List<JSONObject> candidates=variantsFor(load(activity),car);
        SuggestionIndex<JSONObject> index=new SuggestionIndex<>(candidates,e->
            e.optString("brand")+" "+e.optString("model")+" "+e.optString("name")+" "+
            e.optString("generation")+" "+e.optString("bodyType")+" "+e.optString("phase")+" "+
            e.optString("market")+" "+e.optString("modelAliases"));
        LinearLayout form=activity.fields();
        activity.text(form,"Подходящие варианты: "+car.optString("name")+" · "+
            (car.optString("year").isEmpty()?"год не указан":car.optString("year"))+
            (car.optString("bodyType").isEmpty()?"":" · "+car.optString("bodyType")),14,activity.secondaryColor(),false);
        EditText search=activity.field(form,"Уточнить поколение или кузов",false);
        ListView list=new ListView(activity);
        List<JSONObject> visible=new ArrayList<>();
        ArtworkAdapter adapter=new ArtworkAdapter(activity,visible);
        list.setAdapter(adapter);
        form.addView(list,new LinearLayout.LayoutParams(-1,activity.dp(250)));
        TextView status=activity.text(form,"",13,activity.secondaryColor(),false);
        Button ownPhoto=new Button(activity);
        ownPhoto.setText("Добавить своё фото");
        form.addView(ownPhoto);
        Runnable filter=()->{
            String query=search.getText().toString().trim();
            visible.clear();visible.addAll(query.isEmpty()?candidates:index.find(query,80));
            adapter.notifyDataSetChanged();
            status.setText(visible.isEmpty()?(car.optString("year").isEmpty()?
                "Укажите год выпуска в карточке автомобиля или добавьте своё фото.":
                "Точного изображения пока нет. Проверьте модель, год и кузов или добавьте своё фото."):
                "Найдено: "+visible.size()+" · выберите точный вариант.");
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){filter.run();}
            public void afterTextChanged(Editable s){}
        });
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Фотографии автомобилей")
            .setView(form).setNegativeButton("Отмена",null).create();
        ownPhoto.setOnClickListener(v->{dialog.dismiss();activity.pickPhoto("car",car.optString("id"));});
        list.setOnItemClickListener((parent,v,pos,id)->{
            if(pos<visible.size()){JSONObject entry=visible.get(pos);dialog.dismiss();preview(activity,car,entry);}
        });
        filter.run();dialog.show();
    }

    private static final class ArtworkAdapter extends BaseAdapter {
        private final MainActivity activity;
        private final List<JSONObject> entries;
        private final android.util.LruCache<String,Bitmap> thumbnails=new android.util.LruCache<String,Bitmap>(4*1024*1024){
            @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
        };
        ArtworkAdapter(MainActivity activity,List<JSONObject> entries){this.activity=activity;this.entries=entries;}
        public int getCount(){return entries.size();}
        public JSONObject getItem(int position){return entries.get(position);}
        public long getItemId(int position){return position;}
        private Bitmap thumbnail(JSONObject e){
            String key=e.optString("id");
            Bitmap cached=thumbnails.get(key);
            if(cached!=null)return cached;
            try{
                byte[] bytes=read(activity,e.optString("root")+"/"+e.optString("file"),360*1024);
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                if(options.outWidth<=0||options.outHeight<=0||options.outWidth>1440||options.outHeight>1440)return null;
                int sample=1;
                while(Math.max(options.outWidth,options.outHeight)/sample>320)sample*=2;
                options.inJustDecodeBounds=false;
                options.inSampleSize=sample;
                Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                if(bitmap!=null)thumbnails.put(key,bitmap);
                return bitmap;
            }catch(IOException|RuntimeException error){return null;}
        }
        @Override public android.view.View getView(int position,android.view.View recycled,android.view.ViewGroup parent){
            LinearLayout row;
            if(recycled instanceof LinearLayout)row=(LinearLayout)recycled;
            else{
                row=new LinearLayout(activity);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setPadding(activity.dp(4),activity.dp(6),activity.dp(4),activity.dp(6));
                ImageView thumb=new ImageView(activity);
                thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
                row.addView(thumb,new LinearLayout.LayoutParams(activity.dp(100),activity.dp(70)));
                TextView label=new TextView(activity);
                label.setTextColor(activity.foregroundColor());label.setTextSize(14);
                label.setPadding(activity.dp(10),0,0,0);
                row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            }
            JSONObject entry=getItem(position);
            ((ImageView)row.getChildAt(0)).setImageBitmap(thumbnail(entry));
            ((TextView)row.getChildAt(1)).setText(variantLabel(entry));
            return row;
        }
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
        final byte[] mask=VehiclePaint.loadMask(activity,entry);
        final Bitmap[] shown={bitmap};
        final String[] selectedPhoto={Base64.encodeToString(bytes,Base64.NO_WRAP)};
        final int[] selectedColor={0};
        Spinner colors=null;
        if(mask!=null){
            activity.text(form,"Цвет кузова",14,activity.secondaryColor(),false);
            colors=new Spinner(activity);
            colors.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,VehiclePaint.NAMES));
            form.addView(colors);
        }
        if(!regions.isEmpty()){
            Button previewLights=new Button(activity);
            previewLights.setText("Проверить мигание фар");
            previewLights.setEnabled(android.animation.ValueAnimator.areAnimatorsEnabled());
            previewLights.setOnClickListener(v->image.preview());
            form.addView(previewLights);
        }else{
            activity.text(form,"Автоматическая разметка фар пока отсутствует. Её можно настроить позже.",13,activity.secondaryColor(),false);
        }
        activity.text(form,variantLabel(entry),14,activity.secondaryColor(),false);
        activity.text(form,"Подтвердите соответствие кузова, поколения и рестайлинга.",15,activity.foregroundColor(),true);
        if(!approvedSource(entry)){
            TextView credit=activity.text(form,"Сведения об изображении",12,activity.secondaryColor(),false);
            credit.setOnClickListener(v->showCredit(activity,entry));
        }
        ScrollView scroll=new ScrollView(activity);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(entry.optString("name")).setView(scroll)
            .setNegativeButton("Назад",(d,i)->choose(activity,car))
            .setPositiveButton("Использовать фото",(d,i)->{
                try{
                    JSONObject chosen=new JSONObject(entry.toString());
                    chosen.put("selectedColor",VehiclePaint.IDS[selectedColor[0]]);
                    activity.applyCatalogPhoto(car,chosen,selectedPhoto[0]);
                }catch(JSONException error){
                    Toast.makeText(activity,"Не удалось выбрать изображение",Toast.LENGTH_LONG).show();
                }
            }).create();
        dialog.setOnDismissListener(d->{
            if(shown[0]!=bitmap)shown[0].recycle();
            bitmap.recycle();
        });
        dialog.show();
        if(colors!=null){
            final Spinner selector=colors;
            selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
                public void onNothingSelected(android.widget.AdapterView<?> parent){}
                public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View v,int pos,long id){
                    if(!dialog.isShowing()||pos==selectedColor[0])return;
                    if(pos==0){
                        Bitmap old=shown[0];shown[0]=bitmap;
                        image.replaceBitmap(bitmap);
                        if(old!=bitmap)old.recycle();
                        selectedColor[0]=0;
                        selectedPhoto[0]=Base64.encodeToString(bytes,Base64.NO_WRAP);
                        return;
                    }
                    selector.setEnabled(false);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    new Thread(()->{
                        Bitmap painted=null;
                        String encoded=null;
                        try{
                            painted=VehiclePaint.render(bytes,mask,pos);
                            encoded=PhotoSupport.encodeArtwork(painted);
                        }catch(IOException|RuntimeException error){
                            if(painted!=null)painted.recycle();
                            painted=null;
                        }
                        final Bitmap ready=painted;
                        final String data=encoded;
                        activity.runOnUiThread(()->{
                            if(activity.isDestroyed()||!dialog.isShowing()){
                                if(ready!=null)ready.recycle();
                                return;
                            }
                            if(ready==null){
                                selector.setSelection(selectedColor[0]);
                                selector.setEnabled(false);
                                Toast.makeText(activity,"Маска окраски недоступна",Toast.LENGTH_LONG).show();
                            }else{
                                Bitmap old=shown[0];shown[0]=ready;image.replaceBitmap(ready);
                                if(old!=bitmap)old.recycle();
                                selectedColor[0]=pos;selectedPhoto[0]=data;
                                selector.setEnabled(true);
                            }
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        });
                    },"recolor-vehicle").start();
                }
            });
        }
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
