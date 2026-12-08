package ru.ant16300.moeavto;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.widget.*;
import android.view.*;
import org.json.*;
public class MainActivity extends Activity {
 LinearLayout root;
 GarageStore store;
 BackupController backup;
 JSONArray cars, events;
 int selected;

 int bg=0xff101b20, panel=0xff20343a, accent=0xff80dfcf;
 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  store = new GarageStore(this);
  backup = new BackupController(this);
  try {
   reload();
   show();
  } catch (RuntimeException error) {
   android.util.Log.e("MoeAvto", "Could not read the garage", error);
   base();
   label("Не удалось открыть журнал. Данные не были заменены.", 20);
  }
 }

 private void reload() {
  GarageStore.Snapshot snapshot = store.load();
  cars = snapshot.cars;
  events = snapshot.events;
  selected = Math.max(0, Math.min(snapshot.selected, cars.length() - 1));
 }

 void save() {
  try {
   store.save(cars, events, selected);
  } catch (RuntimeException error) {
   reload();
   throw error;
  }
 }

 void restore(GarageStore.Snapshot snapshot) {
  store.save(snapshot.cars, snapshot.events, snapshot.selected);
  reload();
  show();
 }

 @Override protected void onActivityResult(int request, int result, Intent data) {
  super.onActivityResult(request, result, data);
  backup.onResult(request, result, data);
 }

 @Override protected void onDestroy() {
  backup.close();
  store.close();
  super.onDestroy();
 }
 int dp(int n){return (int)(n*getResources().getDisplayMetrics().density);}
 TextView label(String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(Color.WHITE);t.setPadding(dp(8),dp(10),dp(8),dp(10));root.addView(t);return t;}
 void button(String s,Runnable action){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextColor(accent);root.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->action.run());}
 void base(){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(16),dp(32),dp(16),dp(32));root.setBackgroundColor(bg);scroll.addView(root);setContentView(scroll);}
 JSONObject car(){return cars.optJSONObject(selected);}
 void show(){base();label("Моё авто",30);if(cars.length()==0){label("Добавьте первый автомобиль",18);}else{JSONObject c=car();label(c.optString("name"),24);label("Пробег: "+c.optLong("km")+" км",18);double total=0;for(int i=0;i<events.length();i++){JSONObject e=events.optJSONObject(i);if(e.optString("car").equals(c.optString("id")))total+=e.optDouble("cost",0);}label("Всего расходов: "+String.format(java.util.Locale.forLanguageTag("ru"),"%.2f ₽",total),20);button("Добавить событие",()->event());button("История обслуживания и расходов",()->history());button("Выбрать автомобиль",()->choose());}button("Добавить автомобиль",()->addCar());button("Резервная копия", backup::choose);}
 EditText field(LinearLayout l,String hint,boolean numeric){EditText e=new EditText(this);e.setHint(hint);e.setSingleLine(true);if(numeric)e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);l.addView(e);return e;}
 LinearLayout fields(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(20),dp(8),dp(20),dp(8));return l;}
 void addCar(){LinearLayout l=fields();EditText name=field(l,"Марка и модель",false),km=field(l,"Пробег, км",true);AlertDialog d=new AlertDialog.Builder(this).setTitle("Новый автомобиль").setView(l).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();d.setOnShowListener(x->d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{try{String n=name.getText().toString().trim();long k=Long.parseLong(km.getText().toString());if(n.isEmpty()||k<0)throw new Exception();JSONObject c=new JSONObject();c.put("id",java.util.UUID.randomUUID().toString());c.put("name",n);c.put("km",k);cars.put(c);selected=cars.length()-1;save();d.dismiss();show();}catch(Exception ex){name.setError("Проверьте название и пробег");}}));d.show();}
 void choose(){String[] names=new String[cars.length()];for(int i=0;i<names.length;i++)names[i]=cars.optJSONObject(i).optString("name");new AlertDialog.Builder(this).setTitle("Гараж").setItems(names,(d,i)->{selected=i;try{save();show();}catch(RuntimeException error){Toast.makeText(this,"Не удалось выбрать автомобиль",Toast.LENGTH_LONG).show();}}).show();}
 void event(){LinearLayout l=fields();Spinner type=new Spinner(this);type.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"ТО","Ремонт","Заправка","Запчасти","Страховка","Прочее"}));l.addView(type);EditText desc=field(l,"Описание",false),km=field(l,"Пробег, км",true),cost=field(l,"Стоимость, ₽",true);km.setText(""+car().optLong("km"));AlertDialog d=new AlertDialog.Builder(this).setTitle("Событие").setView(l).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();d.setOnShowListener(x->d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{try{long k=Long.parseLong(km.getText().toString());double p=Double.parseDouble(cost.getText().toString().replace(',','.'));if(k<0||p<0||!Double.isFinite(p))throw new Exception();JSONObject e=new JSONObject();e.put("car",car().optString("id"));e.put("type",type.getSelectedItem().toString());e.put("description",desc.getText().toString());e.put("km",k);e.put("cost",p);e.put("time",System.currentTimeMillis());events.put(e);car().put("km",Math.max(k,car().optLong("km")));save();d.dismiss();show();}catch(Exception ex){cost.setError("Проверьте стоимость и пробег");}}));d.show();}
 void history(){base();label("История",26);button("Назад",()->show());for(int i=events.length()-1;i>=0;i--){JSONObject e=events.optJSONObject(i);if(!e.optString("car").equals(car().optString("id")))continue;label(e.optString("type")+" · "+new java.text.SimpleDateFormat("dd.MM.yyyy",java.util.Locale.getDefault()).format(new java.util.Date(e.optLong("time")))+"\n"+e.optString("description")+"\n"+e.optLong("km")+" км · "+e.optDouble("cost")+" ₽",17);}}
}
