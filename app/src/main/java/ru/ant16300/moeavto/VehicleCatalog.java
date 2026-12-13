package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.util.Linkify;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Offline catalogue of names. A typed make/model is always accepted. */
final class VehicleCatalog {
 private VehicleCatalog(){}
 private static final String SEED="AC|Acura|Aion|Aiways|Aito|Alfa Romeo|Alpina|Alpine|AMC|Arcfox|Ariel|Aston Martin|Audi|Aurus|Avatr|BAIC|Baojun|Bentley|Bestune|BMW|Borgward|Brilliance|Bugatti|Buick|BYD|Cadillac|Caterham|Changan|Chery|Chevrolet|Chrysler|Citroën|Cupra|Dacia|Daewoo|Daihatsu|Datsun|Deepal|DeLorean|Denza|Dodge|Dongfeng|DS|Eagle|Exeed|FAW|Ferrari|Fiat|Fisker|Ford|Foton|GAC|GAZ|Geely|Genesis|GMC|Great Wall|Hafei|Haima|Haval|Hindustan|HiPhi|Holden|Honda|Hongqi|Hummer|Hyundai|iCAR|Ineos|Infiniti|Iran Khodro|Isuzu|IVECO|JAC|Jaecoo|Jaguar|Jeep|Jetour|Jetta|Jinbei|KAIYI|Karma|KGM|Kia|Koenigsegg|Lada|Lamborghini|Lancia|Land Rover|Leapmotor|Lexus|Li Auto|Lifan|Lincoln|Lotus|Lucid|Lynk & Co|Mahindra|MAN|Maserati|Maxus|Maybach|Mazda|McLaren|Mercedes-Benz|Mercury|MG|MINI|Mitsubishi|Morgan|Moskvich|Neta|NIO|Nissan|Oldsmobile|Omoda|Opel|Ora|Pagani|Perodua|Peugeot|Plymouth|Polestar|Pontiac|Porsche|Proton|RAM|Ravon|Renault|Rimac|Rivian|Rolls-Royce|Rover|Saab|Saipa|Saturn|Scion|SEAT|Seres|Skoda|Skywell|Smart|Sollers|Soueast|SsangYong|Subaru|Suzuki|Tank|Tata|Tesla|Toyota|Trabant|Triumph|UAZ|Vauxhall|Venucia|VinFast|Volkswagen|Volvo|Voyah|Wartburg|Wey|Wuling|XPeng|Yangwang|Zeekr|Zotye|ZAZ|ZX Auto|ВАЗ|ГАЗ|ЗАЗ|ЗИЛ|ИЖ|КАМАЗ|Лада|ЛуАЗ|МАЗ|Москвич|ПАЗ|РАФ|Соллерс|ТагАЗ|УАЗ|Урал|ЯМЗ|Aprilia|Bajaj|Benelli|CFMoto|Ducati|Harley-Davidson|Husqvarna|Indian|Kawasaki|KTM|Moto Guzzi|Royal Enfield|SYM|Vespa|Yamaha";
 private static final String ASSET="vehicle-catalog.tsv";
 private static final String CREDIT="Источники каталога: VehiclesDB (https://vehiclesdb.com), CC BY 4.0, версия 2026.12.2. Дополнено локальными названиями.";
 private static volatile SortedMap<String,List<String>> cached;
 static String[] brands(){
  String[] result=SEED.split("\\|"); Arrays.sort(result,String.CASE_INSENSITIVE_ORDER);return result;
 }
 static SortedMap<String,List<String>> load(Context context){
  SortedMap<String,List<String>> result=cached;
  if(result!=null)return result;
  synchronized(VehicleCatalog.class){
   if(cached!=null)return cached;
   result=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
   try(BufferedReader reader=new BufferedReader(new InputStreamReader(context.getAssets().open(ASSET),StandardCharsets.UTF_8))){
    String line;
    while((line=reader.readLine())!=null){
     String[] fields=line.split("\\t",-1);
     if(fields.length==0||fields[0].trim().isEmpty())continue;
     List<String> models=new ArrayList<>();
     for(int i=1;i<fields.length;i++)if(!fields[i].isEmpty())models.add(fields[i]);
     result.put(fields[0],Collections.unmodifiableList(models));
    }
   } catch(IOException e){android.util.Log.w("MoeAvto","Vehicle catalogue unavailable",e);}
   for(String brand:brands())if(!result.containsKey(brand))result.put(brand,Collections.emptyList());
   cached=Collections.unmodifiableSortedMap(result);return cached;
  }
 }
 static String[] entries(Context context){
  SortedMap<String,List<String>> data=load(context);
  List<String> names=new ArrayList<>(data.keySet());
  for(Map.Entry<String,List<String>> e:data.entrySet())
   for(String model:e.getValue())names.add(e.getKey()+" "+model);
  return names.toArray(new String[0]);
 }
 static ArrayAdapter<String> suggestionAdapter(Context context){
  List<String> names=Arrays.asList(entries(context));
  VehiclePhotos.SuggestionIndex<String> index=new VehiclePhotos.SuggestionIndex<>(names,n->n);
  return new ArrayAdapter<String>(context,android.R.layout.simple_dropdown_item_1line,new ArrayList<>()){
   private final android.widget.Filter filter=new android.widget.Filter(){
    @Override protected FilterResults performFiltering(CharSequence constraint){
     List<String> result=constraint==null?Collections.emptyList():index.find(constraint.toString(),40);
     FilterResults results=new FilterResults();results.values=result;results.count=result.size();return results;
    }
    @Override protected void publishResults(CharSequence constraint,FilterResults results){
     setNotifyOnChange(false);clear();
     if(results.values instanceof List)for(Object value:(List<?>)results.values)add((String)value);
     notifyDataSetChanged();
    }
   };
   @Override public android.widget.Filter getFilter(){return filter;}
  };
 }
 static void choose(Context context,AutoCompleteTextView target){
  SortedMap<String,List<String>> data=load(context);
  chooseList(context,"Марки автомобилей","Поиск марки",new ArrayList<>(data.keySet()),brand->{
   List<String> models=data.get(brand);
   if(models==null||models.isEmpty()){fill(target,brand+" ");return;}
   chooseList(context,brand+" — модели","Поиск модели",models,model->fill(target,brand+" "+model),
       ()->fill(target,brand+" "),false);
  },target::requestFocus,true);
 }
 private interface Choice {void select(String value);}
 private static void fill(AutoCompleteTextView target,String value){
  target.setText(value,false);target.setSelection(target.length());target.requestFocus();
 }
 private static void chooseList(Context context,String title,String hint,List<String> items,Choice choice,Runnable custom,boolean credit){
  LinearLayout box=new LinearLayout(context);box.setOrientation(LinearLayout.VERTICAL);
  int pad=(int)(16*context.getResources().getDisplayMetrics().density);box.setPadding(pad,0,pad,0);
  EditText search=new EditText(context);search.setSingleLine(true);search.setHint(hint);box.addView(search);
  ListView list=new ListView(context);
  ArrayAdapter<String> adapter=new ArrayAdapter<>(context,android.R.layout.simple_list_item_1,new ArrayList<>(items));
  list.setAdapter(adapter);box.addView(list,new LinearLayout.LayoutParams(-1,(int)(260*context.getResources().getDisplayMetrics().density)));
  if(credit){
   TextView source=new TextView(context);source.setText("VehiclesDB · CC BY 4.0 · Источники");
   source.setPadding(0,pad/2,0,pad/2);source.setTextColor(0xff438b79);source.setOnClickListener(v->credits(context));box.addView(source);
  }
  AlertDialog dialog=new AlertDialog.Builder(context).setTitle(title).setView(box)
    .setNegativeButton("Отмена",null).setNeutralButton("Ввести вручную",(d,i)->custom.run()).create();
  search.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){adapter.getFilter().filter(s);}
   public void afterTextChanged(Editable s){}
  });
  list.setOnItemClickListener((parent,v,pos,id)->{
   String item=adapter.getItem(pos);dialog.dismiss();if(item!=null)choice.select(item);
  });dialog.show();
 }
 static void credits(Context context){
  StringBuilder message=new StringBuilder(CREDIT+"\nЛицензия: https://creativecommons.org/licenses/by/4.0/\n\n");
  try(BufferedReader reader=new BufferedReader(new InputStreamReader(context.getAssets().open("vehicle-catalog-attribution.txt"),StandardCharsets.UTF_8))){
   String line;while((line=reader.readLine())!=null)message.append(line).append('\n');
  }catch(IOException e){message.append("https://github.com/vehiclesdb/vehiclesdb/blob/v2026.12.2/ATTRIBUTION.md");}
  AlertDialog dialog=new AlertDialog.Builder(context).setTitle("Источники каталога").setMessage(message.toString()).setPositiveButton("Закрыть",null).show();
  TextView info=dialog.findViewById(android.R.id.message);
  if(info!=null){Linkify.addLinks(info,Linkify.WEB_URLS);info.setTextIsSelectable(true);}
 }
}
