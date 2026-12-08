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
 void show(){base();label("Моё авто",30);if(cars.length()==0){label("Добавьте первый автомобиль",18);}else{JSONObject c=car();label(c.optString("name"),24);label("Пробег: "+c.optLong("km")+" км",18);double total=0;for(int i=0;i<events.length();i++){JSONObject e=events.optJSONObject(i);if(e.optString("car").equals(c.optString("id")))total+=e.optDouble("cost",0);}label("Всего расходов: "+String.format(java.util.Locale.forLanguageTag("ru"),"%.2f ₽",total),20);showFuel(c);button("Добавить событие",()->event(-1));button("История обслуживания и расходов",()->history());button("Выбрать автомобиль", this::choose);button("Редактировать автомобиль", () -> editCar(selected));}button("Добавить автомобиль",()->addCar());button("Резервная копия", backup::choose);}
 EditText field(LinearLayout l,String hint,boolean numeric){EditText e=new EditText(this);e.setHint(hint);e.setSingleLine(true);if(numeric)e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);l.addView(e);return e;}
 LinearLayout fields(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(20),dp(8),dp(20),dp(8));return l;}
 void addCar() {
  editCar(-1);
 }

 void editCar(int index) {
  JSONObject existing = cars.optJSONObject(index);
  LinearLayout fields = fields();
  EditText name = field(fields, "Марка и модель", false);
  EditText km = field(fields, "Пробег, км", true);
  km.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  if (existing != null) {
   name.setText(existing.optString("name"));
   km.setText(existing.optString("km"));
  }
  AlertDialog dialog = editor(existing == null ? "Новый автомобиль" : "Автомобиль", fields);
  dialog.setOnShowListener(ignored -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
    .setOnClickListener(v -> {
     String model = name.getText().toString().trim();
     if (model.isEmpty()) {
      name.setError("Укажите марку и модель");
      return;
     }
     long mileage;
     try {
      mileage = Long.parseLong(km.getText().toString().trim());
      if (mileage < 0) throw new NumberFormatException();
     } catch (NumberFormatException error) {
      km.setError("Укажите пробег целым числом");
      return;
     }
     if (persist(() -> {
      JSONObject updated = existing == null ? new JSONObject() : new JSONObject(existing.toString());
      updated.put("name", model);
      updated.put("km", mileage);
      if (existing == null) {
       updated.put("id", java.util.UUID.randomUUID().toString());
       cars.put(updated);
       selected = cars.length() - 1;
      } else {
       cars.put(index, updated);
      }
     })) {
      dialog.dismiss();
      show();
     }
    }));
  dialog.show();
 }

 void choose() {
  String[] names = new String[cars.length()];
  for (int i = 0; i < names.length; i++) {
   names[i] = cars.optJSONObject(i).optString("name");
  }
  new AlertDialog.Builder(this).setTitle("Гараж").setSingleChoiceItems(names, selected, (dialog, index) -> {
   if (persist(() -> selected = index)) {
    dialog.dismiss();
    show();
   }
  }).setNegativeButton("Отмена", null).show();
 }

 private void showFuel(JSONObject vehicle) {
  java.util.Map<String, FuelStatistics.Result> summaries =
    FuelStatistics.calculate(events, vehicle.optString("id"));
  for (java.util.Map.Entry<String, FuelStatistics.Result> entry : summaries.entrySet()) {
   boolean electric = "Электричество".equals(entry.getKey());
   FuelStatistics.Result result = entry.getValue();
   label(entry.getKey() + " · " + result.quantityPer100Km.toPlainString().replace('.', ',')
     + (electric ? " кВт·ч/100 км" : " л/100 км") + " · "
     + result.costPerKm.toPlainString().replace('.', ',') + " ₽/км", 16);
  }
 }

 private static final String[] TYPES = {"ТО", "Ремонт", "Заправка", "Запчасти",
   "Страховка", "Налоги", "Парковка", "Мойка", "Штраф", "Прочее"};

 void event(int index) {
  JSONObject existing = events.optJSONObject(index);
  LinearLayout fields = fields();
  Spinner type = new Spinner(this);
  type.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, TYPES));
  fields.addView(type);
  EditText description = field(fields, "Описание", false);
  EditText km = field(fields, "Пробег, км", true);
  km.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  EditText cost = field(fields, "Стоимость, ₽", true);
  LinearLayout fuelFields = new LinearLayout(this);
  fuelFields.setOrientation(LinearLayout.VERTICAL);
  fields.addView(fuelFields);
  Spinner fuel = new Spinner(this);
  fuel.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, FuelStatistics.FUELS));
  fuelFields.addView(fuel);
  EditText quantity = field(fuelFields, "Количество, л или кВт·ч", true);
  CheckBox full = new CheckBox(this);
  full.setText("Полный бак или заряд до 100%");
  fuelFields.addView(full);
  TextView rate = new TextView(this);
  fuelFields.addView(rate);
  android.text.TextWatcher priceWatcher = new android.text.TextWatcher() {
   @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
   @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
    try {
     java.math.BigDecimal volume = asDecimal(quantity);
     java.math.BigDecimal price = asDecimal(cost);
     if (volume.signum() <= 0 || price.signum() < 0) {
      rate.setText("");
      return;
     }
     rate.setText(price.divide(volume, 2, java.math.RoundingMode.HALF_UP)
       .toPlainString().replace('.', ',') + " ₽ за единицу");
    } catch (NumberFormatException error) {
     rate.setText("");
    }
   }
   @Override public void afterTextChanged(android.text.Editable editable) {}
  };
  quantity.addTextChangedListener(priceWatcher);
  cost.addTextChangedListener(priceWatcher);
  type.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
   @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
    fuelFields.setVisibility("Заправка".equals(TYPES[position]) ? View.VISIBLE : View.GONE);
   }
   @Override public void onNothingSelected(AdapterView<?> parent) {
    fuelFields.setVisibility(View.GONE);
   }
  });
  fuelFields.setVisibility(View.GONE);
  final java.time.format.DateTimeFormatter dates = java.time.format.DateTimeFormatter
    .ofPattern("dd.MM.uuuu", java.util.Locale.ROOT)
    .withResolverStyle(java.time.format.ResolverStyle.STRICT);
  EditText date = field(fields, "Дата, ДД.ММ.ГГГГ", false);
  java.time.ZoneId zone = java.time.ZoneId.systemDefault();
  date.setText((existing == null ? java.time.LocalDate.now(zone)
    : java.time.Instant.ofEpochMilli(existing.optLong("time")).atZone(zone).toLocalDate()).format(dates));
  km.setText(Long.toString(existing == null ? car().optLong("km") : existing.optLong("km")));
  if (existing != null) {
   int selectedType = java.util.Arrays.asList(TYPES).indexOf(existing.optString("type"));
   type.setSelection(selectedType < 0 ? TYPES.length - 1 : selectedType);
   description.setText(existing.optString("description"));
   cost.setText(existing.optString("cost"));
   int fuelType = java.util.Arrays.asList(FuelStatistics.FUELS).indexOf(existing.optString("fuel"));
   fuel.setSelection(Math.max(0, fuelType));
   quantity.setText(existing.optString("quantity"));
   full.setChecked(existing.optBoolean("full"));
  }
  AlertDialog dialog = editor(existing == null ? "Событие" : "Редактировать событие", fields);
  dialog.setOnShowListener(ignored -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
    .setOnClickListener(v -> {
     long mileage;
     try {
      mileage = Long.parseLong(km.getText().toString().trim());
      if (mileage < 0) throw new NumberFormatException();
     } catch (NumberFormatException error) {
      km.setError("Укажите пробег целым числом");
      return;
     }
     double price;
     try {
      price = asDecimal(cost).doubleValue();
      if (price < 0 || !Double.isFinite(price)) throw new NumberFormatException();
     } catch (NumberFormatException error) {
      cost.setError("Укажите неотрицательную стоимость");
      return;
     }
     boolean isFill = "Заправка".equals(type.getSelectedItem());
     String volume;
     try {
      if (isFill && quantity.length() > 0) {
       java.math.BigDecimal amount = asDecimal(quantity);
       if (amount.signum() <= 0 || amount.compareTo(java.math.BigDecimal.valueOf(1_000_000)) > 0) {
        throw new NumberFormatException();
       }
       volume = amount.stripTrailingZeros().toPlainString();
      } else if (isFill && (existing == null || existing.has("quantity")
        || !"Заправка".equals(existing.optString("type")))) {
       throw new NumberFormatException();
      } else {
       volume = null;
      }
     } catch (NumberFormatException error) {
      quantity.setError("Укажите положительный объём или энергию");
      return;
     }
     long time;
     try {
      java.time.LocalDate value = java.time.LocalDate.parse(date.getText().toString().trim(), dates);
      if (value.getYear() < 1970 || value.getYear() > 9999) {
       throw new java.time.DateTimeException("Invalid year");
      }
      time = value.atStartOfDay(zone).toInstant().toEpochMilli();
     } catch (java.time.DateTimeException error) {
      date.setError("Проверьте дату в формате ДД.ММ.ГГГГ");
      return;
     }
     if (persist(() -> {
      JSONObject updated = existing == null ? new JSONObject() : new JSONObject(existing.toString());
      updated.put("car", car().optString("id"));
      updated.put("type", type.getSelectedItem().toString());
      updated.put("description", description.getText().toString().trim());
      updated.put("km", mileage);
      updated.put("cost", price);
      updated.put("time", time);
      if (volume != null) {
       updated.put("fuel", fuel.getSelectedItem().toString());
       updated.put("quantity", volume);
       updated.put("full", full.isChecked());
      } else {
       updated.remove("fuel");
       updated.remove("quantity");
       updated.remove("full");
      }
      if (existing == null) events.put(updated);
      else events.put(index, updated);
      car().put("km", Math.max(mileage, car().optLong("km")));
     })) {
      dialog.dismiss();
      if (existing == null) show();
      else history();
     }
    }));
  dialog.show();
 }

 private java.math.BigDecimal asDecimal(EditText field) {
  String text = field.getText().toString().trim().replace(',', '.');
  if (!text.matches("[0-9]{1,14}(\\.[0-9]{1,6})?")) throw new NumberFormatException();
  return new java.math.BigDecimal(text);
 }

 private AlertDialog editor(String title, LinearLayout fields) {
  ScrollView scroll = new ScrollView(this);
  scroll.addView(fields);
  return new AlertDialog.Builder(this).setTitle(title).setView(scroll)
    .setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create();
 }

 private interface Change {
  void apply() throws JSONException;
 }

 private boolean persist(Change change) {
  try {
   change.apply();
   store.save(cars, events, selected);
   return true;
  } catch (JSONException | RuntimeException error) {
   android.util.Log.e("MoeAvto", "Could not save garage", error);
   reload();
   Toast.makeText(this, "Не удалось сохранить изменения", Toast.LENGTH_LONG).show();
   return false;
  }
 }

 private boolean belongsToCar(JSONObject event) {
  return event != null && car().optString("id").equals(event.optString("car"));
 }

 void history() {
  base();
  label("История", 26);
  button("Назад", this::show);
  button("Поделиться отчётом", this::chooseReport);
  java.util.List<Integer> matching = new java.util.ArrayList<>();
  for (int i = events.length() - 1; i >= 0; i--) {
   if (belongsToCar(events.optJSONObject(i))) matching.add(i);
  }
  matching.sort(java.util.Comparator.comparingLong((Integer index) ->
    events.optJSONObject(index).optLong("time")).reversed());
  java.text.DateFormat date = java.text.DateFormat.getDateInstance(
    java.text.DateFormat.MEDIUM, java.util.Locale.forLanguageTag("ru"));
  for (int index : matching) {
   JSONObject record = events.optJSONObject(index);
   String title = record.optString("type") + " · " + date.format(new java.util.Date(record.optLong("time")));
   String fuel = record.optString("fuel");
   String fill = fuel.isEmpty() ? "" : fuel + " · " + record.optString("quantity")
     + ("Электричество".equals(fuel) ? " кВт·ч" : " л")
     + (record.optBoolean("full") ? " · полная\n" : " · частичная\n");
   button(title + "\n" + fill + record.optString("description") + "\n"
      + record.optLong("km") + " км · " + record.optDouble("cost") + " ₽", () -> eventActions(index, title));
  }
  if (matching.isEmpty()) label("История пока пуста", 18);
 }

 private void chooseReport() {
  String[] formats = {"PDF", "CSV"};
  new AlertDialog.Builder(this).setTitle("Формат отчёта")
    .setItems(formats, (dialog, format) -> new AlertDialog.Builder(this)
      .setTitle("Данные в отчёте")
      .setItems(new String[]{"Без названия автомобиля и заметок", "С названием и заметками"},
        (selection, privacy) -> shareReport(format == 0, privacy == 0))
      .setNegativeButton("Отмена", null).show())
    .setNegativeButton("Отмена", null).show();
 }

 private void shareReport(boolean pdf, boolean redact) {
  VehicleReport report = new VehicleReport(car(), events, redact);
  new Thread(() -> {
   try {
    Intent intent = report.createShareIntent(this, pdf);
    runOnUiThread(() -> {
     if (!isFinishing() && !isDestroyed()) {
      startActivity(Intent.createChooser(intent, "Поделиться отчётом"));
     }
    });
   } catch (java.io.IOException | RuntimeException error) {
    runOnUiThread(() -> {
     if (!isFinishing() && !isDestroyed()) {
      Toast.makeText(this, "Не удалось создать отчёт", Toast.LENGTH_LONG).show();
     }
    });
   }
  }, "vehicle-report").start();
 }

 private void eventActions(int index, String title) {
  new AlertDialog.Builder(this).setTitle(title).setItems(
    new String[]{"Редактировать", "Удалить"}, (dialog, action) -> {
     if (action == 0) {
      event(index);
     } else {
      new AlertDialog.Builder(this).setTitle("Удалить запись?")
        .setNegativeButton("Отмена", null)
        .setPositiveButton("Удалить", (confirm, which) -> {
         if (persist(() -> events.remove(index))) history();
        }).show();
     }
    }).show();
 }
}
