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
 JSONArray cars, events, notebook;
 int selected;
 String theme = "system";
 private int screen;
 private static final int PICK_PHOTO = 305;
 private static final int RECOGNIZE_PHOTO = 306;
 private static final int CAPTURE_CAR_PHOTO = 307;
 private static final int PICK_PDF = 308;
 private String pdfEventId, pdfCarId;
 private int recognitionType;
 private String recognitionCar;
 private String receiptFuel;
 private String photoKind;
 private String photoId;
 private String pendingCameraFile;
 private NotebookEditor.Section notebookSection;
 private String journalQuery = "";
 private String journalCategory = "";
 private boolean newestFirst = true;

 private int bg, panel, accent, foreground, secondary, buttonText;
 private boolean dark;

 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  store = new GarageStore(this);
  backup = new BackupController(this);
  try {
   reload();
   restoreLegacyPhotoPolicy();
   applyTheme();
   screen = state == null ? 0 : state.getInt("screen");
   if (state != null) {
    recognitionType = state.getInt("recognitionType");
    recognitionCar = state.getString("recognitionCar");
    receiptFuel = state.getString("receiptFuel");
    photoKind = state.getString("photoKind");
    photoId = state.getString("photoId");
    pendingCameraFile = state.getString("pendingCameraFile");
    pdfEventId = state.getString("pdfEventId");
    pdfCarId = state.getString("pdfCarId");
    String section = state.getString("notebookSection");
    if (section != null) notebookSection = NotebookEditor.Section.valueOf(section);
   }
   if (state == null && openReminderIntent(getIntent())) { /* Exact event opened. */ }
   else if (notebookSection != null && car() != null) notebook(notebookSection);
   else if (state != null && state.getBoolean("showingReminders") && car() != null) reminders();
   else openScreen(screen);
   ReminderReceiver.refresh(this);
  } catch (RuntimeException error) {
   android.util.Log.e("MoeAvto", "Could not read the garage", error);
   applyTheme();
   base(false);
   label("Не удалось открыть журнал. Данные не были заменены.", 20);
  }
 }

 @Override protected void onSaveInstanceState(Bundle state) {
  state.putInt("screen", screen);
  state.putBoolean("showingReminders", showingReminders);
  state.putInt("recognitionType", recognitionType);
  state.putString("recognitionCar", recognitionCar);
  state.putString("receiptFuel", receiptFuel);
  state.putString("photoKind", photoKind);
  state.putString("photoId", photoId);
  state.putString("pendingCameraFile", pendingCameraFile);
  state.putString("pdfEventId", pdfEventId);
  state.putString("pdfCarId", pdfCarId);
  if (notebookSection != null) state.putString("notebookSection", notebookSection.name());
  super.onSaveInstanceState(state);
 }

 private void applyTheme() {
  int mode = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
  dark = "dark".equals(theme) || ("system".equals(theme)
    && mode == android.content.res.Configuration.UI_MODE_NIGHT_YES);
  setTheme(dark ? R.style.Theme_MoeAvto_Dark : R.style.Theme_MoeAvto_Light);
  bg = dark ? 0xff101a1c : 0xfff4f7f6;
  panel = dark ? 0xff1b2b2c : 0xffffffff;
  accent = dark ? 0xff77dec0 : 0xff116b52;
  foreground = dark ? 0xfff2f7f6 : 0xff152a28;
  secondary = dark ? 0xffa2b9b6 : 0xff576f68;
  buttonText = dark ? 0xff10382e : Color.WHITE;
  androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
  androidx.core.view.WindowInsetsControllerCompat controller =
    androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
  controller.setAppearanceLightStatusBars(!dark);
  controller.setAppearanceLightNavigationBars(!dark);
 }

 private void reload() {
  GarageStore.Snapshot snapshot = store.load();
  theme = snapshot.theme;
  cars = snapshot.cars;
  events = snapshot.events;
  notebook = snapshot.notebook;
  selected = Math.max(0, Math.min(snapshot.selected, cars.length() - 1));
 }

 // Preserve personal images and approved legacy images, without recreating any lamp geometry.
 static boolean migrateLegacyPhotoPolicy(JSONArray cars) {
  boolean changed=false;
  for(int i=0;i<cars.length();i++){
   JSONObject vehicle=cars.optJSONObject(i);
   if(vehicle==null)continue;
   JSONObject credit=vehicle.optJSONObject(VehiclePhotos.CREDIT);
   if(credit!=null && !VehiclePhotos.approvedSource(credit)){
    vehicle.remove(PhotoSupport.KEY);
    vehicle.remove("headlightRegions");
    vehicle.remove(VehiclePhotos.CREDIT);
    changed=true;
   }
  }
  return changed;
 }

 private void restoreLegacyPhotoPolicy(){
  try{
   if(migrateLegacyPhotoPolicy(cars))
    store.save(new GarageStore.Snapshot(cars,events,selected,theme,notebook));
  }catch(RuntimeException error){
   android.util.Log.e("MoeAvto","Could not apply legacy photo policy",error);
   reload();
  }
 }

 void restore(GarageStore.Snapshot snapshot) {
  store.save(snapshot);
  ReminderReceiver.refresh(this);
  reload();
  recreate();
 }

 @Override protected void onActivityResult(int request, int result, Intent data) {
  super.onActivityResult(request, result, data);
  backup.onResult(request, result, data);
  if(request==PICK_PDF){
   String event=pdfEventId,car=pdfCarId;
   pdfEventId=null;pdfCarId=null;
   if(result==RESULT_OK&&data!=null&&data.getData()!=null&&event!=null&&car!=null)
    PdfAttachmentEditor.importFile(this,data.getData(),car,event);
   return;
  }
  if (request == PICK_PHOTO && result == RESULT_OK && data != null && data.getData() != null) {
   importPhoto(data.getData(), photoKind, photoId);
  }
  if (request == CAPTURE_CAR_PHOTO) {
   java.io.File file=cameraFile(pendingCameraFile);
   pendingCameraFile=null;
   if(file!=null){
    if(result==RESULT_OK && file.isFile() && file.length()>0){
     importPhoto(android.net.Uri.fromFile(file),"car",photoId,file);
    }else{
     file.delete();
     if(result==RESULT_OK)Toast.makeText(this,"Камера не сохранила снимок",Toast.LENGTH_LONG).show();
    }
   }
  }
  if (request == RECOGNIZE_PHOTO && result == RESULT_OK && data != null && data.getData() != null) {
   PhotoRecognition.recognize(this, data.getData(), recognitionType);
  }
 }

 private void chooseRecognition() {
  new AlertDialog.Builder(this).setTitle("Что распознать?")
    .setItems(PhotoRecognition.DOCUMENT_TYPES, (dialog, index) -> {
     receiptFuel = null;
     recognitionType = index;
     recognitionCar = car().optString("id");
     Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
       .addCategory(Intent.CATEGORY_OPENABLE);
     try {
      startActivityForResult(picker, RECOGNIZE_PHOTO);
     } catch (ActivityNotFoundException error) {
      Toast.makeText(this, "Системный выбор фото недоступен", Toast.LENGTH_LONG).show();
     }
    }).show();
 }

 void reviewedRecognition(int type, PhotoRecognition.Result result) {
  if (car() == null || !car().optString("id").equals(recognitionCar)) {
   Toast.makeText(this, "Автомобиль сменился. Выберите фото ещё раз.", Toast.LENGTH_LONG).show();
   return;
  }
  if (type == 2) {
   new MileageEditor(this).reading(-1,result.mileage);
  } else if (type == 3) {
   new NotebookEditor(this, NotebookEditor.Section.DOCUMENTS).edit(-1, result);
  } else {
   String forFuel = receiptFuel;
   receiptFuel = null;
   event(-1, result, forFuel);
  }
 }

 void pickPhoto(String kind, String id) {
  if("car".equals(kind)){
   new AlertDialog.Builder(this).setTitle("Добавить фото авто")
    .setNeutralButton("Галерея",(dialog,choice)->pickGalleryPhoto(kind,id))
    .setPositiveButton("Камера",(dialog,choice)->captureCarPhoto(id))
    .setNegativeButton("Отмена",null).show();
   return;
  }
  pickGalleryPhoto(kind,id);
 }

 private java.io.File cameraFile(String name){
  if(name==null || !name.matches("car-[A-Za-z0-9_-]+\\.jpg"))return null;
  return new java.io.File(new java.io.File(getCacheDir(),"car-capture"),name);
 }

 private void captureCarPhoto(String id){
  java.io.File file=null;
  try{
   java.io.File dir=new java.io.File(getCacheDir(),"car-capture");
   if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("Camera cache unavailable");
   java.io.File[] stale=dir.listFiles();
   if(stale!=null)for(java.io.File old:stale)
    if(cameraFile(old.getName())!=null&&old.lastModified()<System.currentTimeMillis()-86400000L)old.delete();
   file=java.io.File.createTempFile("car-",".jpg",dir);
   android.net.Uri uri=androidx.core.content.FileProvider.getUriForFile(this,getPackageName()+".reports",file);
   Intent camera=new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
   camera.putExtra(android.provider.MediaStore.EXTRA_OUTPUT,uri);
   camera.setClipData(android.content.ClipData.newRawUri("Car photo",uri));
   camera.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
   photoKind="car";photoId=id;pendingCameraFile=file.getName();
   startActivityForResult(camera,CAPTURE_CAR_PHOTO);
  }catch(java.io.IOException|RuntimeException error){
   if(file!=null)file.delete();
   pendingCameraFile=null;
   Toast.makeText(this,"Камера недоступна. Выберите фото из галереи.",Toast.LENGTH_LONG).show();
  }
 }

 private void pickGalleryPhoto(String kind, String id) {
  photoKind = kind;
  photoId = id;
  Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
    .addCategory(Intent.CATEGORY_OPENABLE);
  try {
   startActivityForResult(picker, PICK_PHOTO);
  } catch (ActivityNotFoundException error) {
   Toast.makeText(this, "Системный выбор фото недоступен", Toast.LENGTH_LONG).show();
  }
 }

 // Shared import entry for gallery results and instrumentation tests.
 void importPhoto(android.net.Uri source, String kind, String id) {
  importPhoto(source,kind,id,null);
 }

 private boolean photoImportPending;

 private void importPhoto(android.net.Uri source, String kind, String id,java.io.File temporary) {
  if (kind == null || id == null) {if(temporary!=null)temporary.delete();return;}
  if(photoImportPending){
   if(temporary!=null)temporary.delete();
   Toast.makeText(this,"Предыдущее фото ещё подготавливается",Toast.LENGTH_SHORT).show();
   return;
  }
  photoImportPending=true;
  if(!PhotoSupport.enqueuePhotoTask(() -> {
   try {
    String image = PhotoSupport.copy(getContentResolver(), source);
    runOnUiThread(() -> {
     photoImportPending=false;
     if (isFinishing() || isDestroyed()) return;
     if("car".equals(kind))PhotoSupport.confirmOriginalCarPhoto(this,image,
      chosen->saveImportedPhoto(kind,id,chosen));
     else saveImportedPhoto(kind,id,image);
    });
   } catch (java.io.IOException | RuntimeException | OutOfMemoryError error) {
    runOnUiThread(() -> {
     photoImportPending=false;
     if (!isFinishing() && !isDestroyed()) {
      Toast.makeText(this, "Не удалось открыть выбранное фото", Toast.LENGTH_LONG).show();
     }
    });
   }finally{
    if(temporary!=null)temporary.delete();
   }
  })){
   photoImportPending=false;
   if(temporary!=null)temporary.delete();
   Toast.makeText(this,"Предыдущее фото ещё подготавливается",Toast.LENGTH_SHORT).show();
  }
 }

 private void saveImportedPhoto(String kind,String id,String image){
  JSONObject target=findPhotoTarget(kind,id);
  if(target==null){
   Toast.makeText(this,"Запись уже удалена",Toast.LENGTH_LONG).show();
   return;
  }
  if(persist(()->{
   target.put(PhotoSupport.KEY,image);
   if("car".equals(kind)){target.remove("headlightRegions");target.remove(VehiclePhotos.CREDIT);}
  })){
   if(notebookSection!=null)notebook(notebookSection);else openScreen(screen);
  }
 }

 private JSONObject findPhotoTarget(String kind, String id) {
  JSONArray list = "car".equals(kind) ? cars : ("event".equals(kind) ? events : notebook);
  for (int i = 0; i < list.length(); i++) {
   JSONObject item = list.optJSONObject(i);
   if (item != null && id.equals(item.optString("id"))) return item;
  }
  return null;
 }

 @Override protected void onNewIntent(Intent intent) {
  super.onNewIntent(intent);
  refreshReminderStatusOnResume=false;
  pendingExactReminderOffer=false;
  setIntent(intent);
  if(cars!=null && notebook!=null)openReminderIntent(intent);
 }

 // Resolve stable identifiers, never the active garage car or a saved list position.
 static int[] reminderTarget(Intent intent,JSONArray cars,JSONArray notes){
  if(intent==null||!ReminderReceiver.OPEN_REMINDER.equals(intent.getAction()))return null;
  android.net.Uri uri=intent.getData();
  if(uri==null||!"moeavto".equals(uri.getScheme())||!"reminder".equals(uri.getAuthority()))return null;
  java.util.List<String> ids=uri.getPathSegments();
  if(ids.size()!=2||ids.get(0).isEmpty()||ids.get(1).isEmpty())return null;
  for(int c=0;c<cars.length();c++){
   JSONObject vehicle=cars.optJSONObject(c);
   if(vehicle==null||!ids.get(0).equals(vehicle.optString("id")))continue;
   for(int n=0;n<notes.length();n++){
    JSONObject note=notes.optJSONObject(n);
    if(note!=null&&( "reminder".equals(note.optString("kind")) || WorkPlans.notifies(note) || ExpiryRules.enabled(note) || MileageRules.enabled(note))&&ids.get(0).equals(note.optString("car"))&&ids.get(1).equals(note.optString("id")))return new int[]{c,n};
   }
  }
  return null;
 }

 boolean openReminderIntent(Intent intent){
  if(intent==null)return false;
  if(ReminderReceiver.OPEN_REMINDER.equals(intent.getAction())){
   int[] target=reminderTarget(intent,cars,notebook);
   setIntent(new Intent(this,MainActivity.class));
   notebookSection=null;
   if(target==null){
    reminders();
    Toast.makeText(this,"Напоминание больше не доступно",Toast.LENGTH_LONG).show();
    return true;
   }
   if(selected!=target[0]&&!persist(()->selected=target[0])){
    reminders();return true;
   }
   JSONObject note=notebook.optJSONObject(target[1]);
   if(WorkPlans.isPlan(note)){
    plans();
    new WorkPlanEditor(this).actions(note.optString("id"));
   }else if(MileageRules.enabled(note)){
    show();
    new MileageEditor(this).reading(-1,null);
   }else if(ExpiryRules.enabled(note)){
    NotebookEditor.Section section="document".equals(note.optString("kind"))
        ? NotebookEditor.Section.DOCUMENTS : NotebookEditor.Section.PARTS;
    notebook(section);
    new NotebookEditor(this,section).actions(target[1]);
   }else{
    reminders();
    new ReminderEditor(this).actions(target[1]);
   }
   return true;
  }
  if(intent.getBooleanExtra("reminder_screen",false)&&car()!=null){
   setIntent(new Intent(this,MainActivity.class));
   reminders();return true;
  }
  return false;
 }

 boolean pendingExactReminderOffer;
 boolean refreshReminderStatusOnResume;
 private boolean showingReminders;

 @Override protected void onResume() {
  super.onResume();
  // Returning from Android notification/alarm settings must re-evaluate the schedule.
  ReminderReceiver.refresh(this);
  boolean refresh = refreshReminderStatusOnResume;
  refreshReminderStatusOnResume = false;
  if (refresh && showingReminders && car()!=null) reminders();
 }

 @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
  super.onRequestPermissionsResult(request, permissions, grants);
  if (request == 23) {
   ReminderReceiver.refresh(this);
   boolean offerExact = pendingExactReminderOffer;
   pendingExactReminderOffer = false;
   if (showingReminders && car()!=null) reminders();
   if (offerExact && ReminderReceiver.notificationsAllowed(this)) ReminderPermissions.offerExact(this);
  }
 }

 @Override protected void onDestroy() {
  backup.close();
  store.close();
  super.onDestroy();
 }
 int dp(int value) {
  return Math.round(value * getResources().getDisplayMetrics().density);
 }

 TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
  TextView view = new TextView(this);
  view.setText(value);
  view.setTextSize(size);
  view.setTextColor(color);
  if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
  params.bottomMargin = dp(5);
  parent.addView(view, params);
  return view;
 }

 TextView label(String value, int size) {
  return text(root, value, size, foreground, size >= 20);
 }

 private android.graphics.drawable.Drawable surface(int color, int radius, boolean clickable) {
  android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
  shape.setColor(color);
  shape.setCornerRadius(dp(radius));
  if (!clickable) return shape;
  return new android.graphics.drawable.RippleDrawable(
    android.content.res.ColorStateList.valueOf(dark ? 0x28ffffff : 0x22005347), shape, null);
 }

 private Button actionButton(String value, Runnable onClick, boolean primary) {
  Button button = new Button(this);
  button.setText(value);
  button.setTextSize(15);
  button.setAllCaps(false);
  button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
  button.setTextColor(primary ? buttonText : foreground);
  button.setBackground(surface(primary ? accent : panel, 14, true));
  button.setStateListAnimator(null);
  button.setElevation(0f);
  button.setMinimumHeight(dp(48));
  button.setMinHeight(dp(48));
  button.setPadding(dp(14), dp(8), dp(14), dp(8));
  button.setOnClickListener(v -> onClick.run());
  return button;
 }

 private void action(String value, Runnable onClick, boolean primary) {
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
  params.bottomMargin = dp(8);
  root.addView(actionButton(value, onClick, primary), params);
 }

 void button(String value, Runnable onClick) {
  action(value, onClick, false);
 }

 LinearLayout card() {
  LinearLayout card = new LinearLayout(this);
  card.setOrientation(LinearLayout.VERTICAL);
  card.setPadding(dp(14), dp(12), dp(14), dp(10));
  card.setBackground(surface(panel, 19, false));
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
  params.bottomMargin = dp(10);
  root.addView(card, params);
  return card;
 }

 private void base(boolean navigation) {
  showingReminders=false;
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  LinearLayout frame = new LinearLayout(this);
  frame.setOrientation(LinearLayout.VERTICAL);
  frame.setBackgroundColor(bg);
  androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(frame, (view, insets) -> {
   androidx.core.graphics.Insets edges = insets.getInsets(
     androidx.core.view.WindowInsetsCompat.Type.systemBars()
       | androidx.core.view.WindowInsetsCompat.Type.displayCutout());
   view.setPadding(edges.left, edges.top, edges.right, edges.bottom);
   return insets;
  });
  ScrollView scroll = new ScrollView(this);
  scroll.setFillViewport(true);
  frame.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
  root = new LinearLayout(this);
  root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(dp(16), dp(12), dp(16), dp(12));
  scroll.addView(root);
  if (navigation) {
   HorizontalScrollView bar = new HorizontalScrollView(this);
   bar.setFillViewport(true);
   bar.setHorizontalScrollBarEnabled(false);
   bar.setBackgroundColor(panel);
   LinearLayout tabs = new LinearLayout(this);
   tabs.setGravity(Gravity.CENTER);
   bar.addView(tabs);
   String[] names = {"Гараж", "Журнал", "Ещё"};
   int[] icons = {R.drawable.nav_garage, R.drawable.nav_journal, R.drawable.nav_more};
   tabs.setPadding(dp(8), dp(3), dp(8), dp(3));
   for (int i = 0; i < names.length; i++) {
    int index = i;
    boolean active = i == screen || (screen == 3 && i == 2);
    Button tab = new Button(this, null, android.R.attr.borderlessButtonStyle);
    tab.setText(names[i]);
    tab.setAllCaps(false);
    tab.setSingleLine(true);
    tab.setTextSize(12);
    tab.setTextColor(active ? accent : secondary);
    tab.setSelected(active);
    tab.setGravity(Gravity.CENTER);
    tab.setMinimumHeight(dp(56));
    tab.setMinHeight(dp(56));
    tab.setStateListAnimator(null);
    tab.setElevation(0f);
    tab.setPadding(dp(8), dp(4), dp(8), dp(4));
    android.graphics.drawable.Drawable icon = getDrawable(icons[i]).mutate();
    icon.setTint(active ? accent : secondary);
    tab.setCompoundDrawablesWithIntrinsicBounds(null, icon, null, null);
    tab.setCompoundDrawablePadding(dp(3));
    tab.setBackground(surface(active ? (dark ? 0xff264238 : 0xffd5eee3) : panel, 16, true));
    tab.setOnClickListener(v -> openScreen(index));
    LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(-2, -2, 1);
    tabParams.setMarginStart(i == 0 ? 0 : dp(4));
    tabs.addView(tab, tabParams);
   }
   frame.addView(bar);
  }
  setContentView(frame);
  androidx.core.view.ViewCompat.requestApplyInsets(frame);
 }

 private void openScreen(int page) {
  notebookSection = null;
  if (page == 1) history();
  else if (page == 2) settings();
  else if (page == 3) backupScreen();
  else show();
 }

 JSONObject car() {
  return cars.optJSONObject(selected);
 }

 void show() {
  screen = 0;
  base(true);
  text(root, "МОЁ АВТО", 12, accent, true);
  label("Мой гараж", 28);
  if (cars.length() == 0) {
   LinearLayout welcome = card();
   text(welcome, "Ваш гараж пока пуст", 24, foreground, true);
   text(welcome, "Добавьте автомобиль, чтобы записывать пробег, обслуживание и расходы.", 16, secondary, false);
   action("Добавить автомобиль", this::addCar, true);
   return;
  }
  JSONObject vehicle = car();
  LinearLayout summary = card();
  summary.setBackground(surface(panel, 20, false));
  TextView vehicleTitle = text(summary, vehicle.optString("name"), 21, foreground, true);
  vehicleTitle.setOnClickListener(v -> garageMenu(vehicle));
  vehicleTitle.setContentDescription(vehicle.optString("name") + ", управление гаражом");
  String details = vehicle.optString("type");
  if (!vehicle.optString("year").isEmpty()) details += " · " + vehicle.optString("year");
  if (!vehicle.optString("power").isEmpty()) details += " · " + vehicle.optString("power");
  if (!details.isEmpty()) text(summary, details, 15, secondary, false);
  android.graphics.Bitmap image = PhotoSupport.bitmap(vehicle);
  if (image != null) {
   ImageView photo = new ImageView(this);
   photo.setImageBitmap(image);
   photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
   photo.setContentDescription("Фото автомобиля");
   photo.setOnClickListener(v -> photoActions(vehicle, "car", this::show));
   Button editPhoto = actionButton("Изменить фото", () -> photoActions(vehicle, "car", this::show), false);
   editPhoto.setTextSize(13);
   editPhoto.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_add_car_photo, 0, 0, 0);
   editPhoto.setCompoundDrawablePadding(dp(7));
   LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(-2, -2);
   editParams.gravity = Gravity.END;
   summary.addView(editPhoto, editParams);
   summary.addView(photo, new LinearLayout.LayoutParams(-1, dp(148)));
  } else {
   addGarageIllustration(summary, vehicle);
  }
  boolean wide=getResources().getConfiguration().screenWidthDp>=360
      && getResources().getConfiguration().fontScale<=1.15f;
  LinearLayout odometer=new LinearLayout(this);
  odometer.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
  odometer.setGravity(Gravity.CENTER_VERTICAL);
  summary.addView(odometer,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout reading=new LinearLayout(this);
  reading.setOrientation(LinearLayout.VERTICAL);
  odometer.addView(reading,new LinearLayout.LayoutParams(wide?0:-1,-2,wide?1:0));
  text(reading,"Пробег",12,secondary,false);
  text(reading,number(vehicle.optLong("km"))+" км",25,foreground,true);
  Button mileage=actionButton("Обновить пробег",()->new MileageEditor(this).reading(-1,null),false);
  mileage.setTextSize(13);
  mileage.setTextColor(accent);
  mileage.setGravity(Gravity.CENTER);
  mileage.setBackground(surface(dark?0xff264238:0xffe6f4ee,12,true));
  odometer.addView(mileage,new LinearLayout.LayoutParams(wide?-2:-1,-2));
  Double daily=ReminderRules.dailyDistance(events,vehicle,System.currentTimeMillis(),java.time.ZoneId.systemDefault());
  if(daily!=null)text(summary,"В среднем "+number(daily)+" км/сут · "+number(daily*30.4375)+" км/мес",13,secondary,false);

  LinearLayout shortcuts = new LinearLayout(this);
  root.addView(shortcuts);
  String fuelType = defaultFuel();
  dashboardShortcut(shortcuts, "Электричество".equals(fuelType) ? "Зарядка" : "Заправка",
       () -> event(-1, null, fuelType), true, R.drawable.action_fuel);
  dashboardShortcut(shortcuts, "ТО", this::reminders, false, R.drawable.action_service);
  dashboardShortcut(shortcuts, "Событие", () -> event(-1), false, R.drawable.action_add);
  fitDashboardShortcuts(shortcuts);
  showDashboardReminder(vehicle);
  text(root,"Сводка",19,foreground,true);
  showDashboardMetrics(vehicle, fuelType);
  JSONObject nextExpiry=ExpiryRules.next(notebook,vehicle);
  if(nextExpiry!=null){
   LinearLayout expiryCard=card();
   text(expiryCard,"ДОКУМЕНТЫ И ГАРАНТИИ",11,secondary,true);
   text(expiryCard,nextExpiry.optString("title"),18,foreground,true);
   java.time.LocalDate expiry=ExpiryRules.expiry(nextExpiry);
   text(expiryCard,(expiry.isBefore(java.time.LocalDate.now())?"Срок истёк · ":"Действует до ")+expiry.format(ExpiryRules.DATE),14,secondary,false);
   expiryCard.setOnClickListener(v->notebook("document".equals(nextExpiry.optString("kind"))
      ?NotebookEditor.Section.DOCUMENTS:NotebookEditor.Section.PARTS));
  }
  JSONObject nextPlan=WorkPlans.next(notebook,vehicle,System.currentTimeMillis());
  if(nextPlan!=null){
   LinearLayout planned=card();
   text(planned,"ПРЕДСТОЯЩИЕ РАБОТЫ",11,secondary,true);
   text(planned,nextPlan.optString("title"),18,foreground,true);
   text(planned,WorkPlans.detail(nextPlan,vehicle,System.currentTimeMillis()),14,secondary,false);
   planned.setOnClickListener(v -> plans());
  }

  action("Добавить событие", () -> event(-1), true);
  if (!"Электричество".equals(fuelType)) button("Зарядка", () -> event(-1, null, "Электричество"));
  button("Управление гаражом", () -> garageMenu(vehicle));
  button("Добавить автомобиль", this::addCar);
 }

 /** The approved illustration is a packaged resource, not a saved vehicle photo. */
 private void addGarageIllustration(LinearLayout summary, JSONObject vehicle) {
  boolean largeText = getResources().getConfiguration().fontScale > 1.2f
      || getResources().getConfiguration().screenWidthDp < 360;
  FrameLayout hero = new FrameLayout(this);
  hero.setBackground(surface(0xff17372f, 18, false));
  hero.setClipToOutline(true);
  LinearLayout.LayoutParams heroParams = new LinearLayout.LayoutParams(-1, -2);
  heroParams.topMargin = dp(8);
  heroParams.bottomMargin = dp(8);
  summary.addView(hero, heroParams);

  Button addPhoto = new Button(this);
  addPhoto.setAllCaps(false);
  addPhoto.setText("Добавить фото авто");
  addPhoto.setTextColor(0xfff1fff5);
  addPhoto.setTextSize(13);
  addPhoto.setMinHeight(dp(48));
  addPhoto.setMinimumHeight(dp(48));
  addPhoto.setPadding(dp(12), dp(6), dp(12), dp(6));
  addPhoto.setBackground(surface(0xff245344, 13, true));
  addPhoto.setStateListAnimator(null);
  addPhoto.setElevation(0f);
  addPhoto.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_add_car_photo, 0, 0, 0);
  addPhoto.setCompoundDrawablePadding(dp(7));
  addPhoto.setOnClickListener(v -> pickPhoto("car", vehicle.optString("id")));
  ImageView illustration = new ImageView(this);
  illustration.setImageResource(R.drawable.garage_approved);
  illustration.setAdjustViewBounds(true);
  illustration.setScaleType(ImageView.ScaleType.FIT_CENTER);
  illustration.setContentDescription("Иллюстрация автомобиля");
  hero.addView(illustration, new FrameLayout.LayoutParams(-1, -2));
  if (largeText) {
   // Keep the entire approved illustration visible at large accessibility text sizes.
   LinearLayout.LayoutParams standalone = new LinearLayout.LayoutParams(-1,-2);
   standalone.bottomMargin=dp(8);
   summary.addView(addPhoto,standalone);
  } else {
   FrameLayout.LayoutParams buttonParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
   buttonParams.setMargins(dp(8),dp(8),dp(8),dp(8));
   hero.addView(addPhoto,buttonParams);
  }
 }

 void dashboardShortcut(LinearLayout row, String title, Runnable click, boolean primary, int iconRes) {
  Button button = actionButton(title, click, primary);
  button.setGravity(Gravity.CENTER);
  button.setTextSize(13);
  button.setPadding(dp(6), dp(7), dp(6), dp(7));
  button.setMinimumHeight(dp(iconRes == 0 ? 48 : 54));
  button.setMinHeight(dp(iconRes == 0 ? 48 : 54));
  if (iconRes != 0) {
   android.graphics.drawable.Drawable icon = getDrawable(iconRes).mutate();
   icon.setTint(primary ? buttonText : accent);
   button.setCompoundDrawablesWithIntrinsicBounds(null,icon,null,null);
   button.setCompoundDrawablePadding(dp(4));
  }
  LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
  if (row.getChildCount() != 0) params.setMarginStart(dp(6));
  params.bottomMargin = dp(7);
  row.addView(button, params);
 }

 // Keep all labels readable at the user's chosen font size. Reflow only when
 // the actual available width cannot hold three equal-width buttons.
 void fitDashboardShortcuts(LinearLayout row) {
  row.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom) -> {
   int width=right-left;
   if(width<=0)return;
   float required=0;
   for(int i=0;i<row.getChildCount();i++){
    Button button=(Button)row.getChildAt(i);
    required=Math.max(required,button.getPaint().measureText(button.getText().toString())
        +button.getCompoundPaddingLeft()+button.getCompoundPaddingRight()+dp(4));
   }
   boolean stacked=width<Math.ceil(required*row.getChildCount())+dp(6)*(row.getChildCount()-1);
   int orientation=stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL;
   if(row.getOrientation()==orientation)return;
   row.setOrientation(orientation);
   for(int i=0;i<row.getChildCount();i++){
    LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(
        stacked?ViewGroup.LayoutParams.MATCH_PARENT:0,ViewGroup.LayoutParams.WRAP_CONTENT,stacked?0:1);
    if(!stacked&&i!=0)params.setMarginStart(dp(6));
    params.bottomMargin=dp(stacked?5:7);
    row.getChildAt(i).setLayoutParams(params);
   }
  });
 }

 private void garageMenu(JSONObject vehicle) {
  String[] options = {"Выбрать автомобиль", "Добавить автомобиль", "Управление автомобилем",
      "Фото автомобиля", "История цен на топливо", "Записать заправку", "Записать зарядку"};
  new AlertDialog.Builder(this).setTitle("Гараж").setItems(options, (dialog, index) -> {
   switch (index) {
    case 0: choose(); break;
    case 1: addCar(); break;
    case 2: manageCar(); break;
    case 3: photoActions(vehicle, "car", this::show); break;
    case 4: fuel(defaultFuel()); break;
    case 5: event(-1, null, "Электричество".equals(defaultFuel()) ? "Бензин" : defaultFuel()); break;
    case 6: event(-1, null, "Электричество"); break;
   }
  }).show();
 }

 private void showDashboardReminder(JSONObject vehicle) {
  long now=System.currentTimeMillis();
  java.time.ZoneId zone=java.time.ZoneId.systemDefault();
  Double daily=ReminderRules.dailyDistance(events,vehicle,now,zone);
  JSONObject reminder = ReminderRules.next(notebook, vehicle,daily,now,zone);
  LinearLayout panel = card();
  panel.setBackground(surface(reminder==null?this.panel:(dark ? 0xff3b3024 : 0xfffff0dd),20,false));
  text(panel,"БЛИЖАЙШЕЕ НАПОМИНАНИЕ",11,reminder==null?secondary:(dark?0xffffd39a:0xff925a14),true);
  int[] status=ReminderRules.status(notebook,vehicle,now);
  if(status[0]>0)text(panel,"Активных: "+status[0]+" · Пора выполнить: "+status[1],13,secondary,false);
  if (reminder == null) {
   text(panel, "Напоминаний пока нет", 17, foreground, true);
   panel.setOnClickListener(v -> reminders());
   return;
  }
  text(panel, reminder.optString("title"), 19, foreground, true);
  String detail = ReminderRules.isDue(reminder, vehicle, now) ? "Пора выполнить"
    : reminder.has("km") ? "Осталось " + number(reminder.optLong("km") - vehicle.optLong("km")) + " км"
    : ReminderRules.summary(reminder);
  text(panel, detail, 15, secondary, false);
  long step=reminder.optLong("repeatKm",0);
  long target=reminder.optLong("km",-1);
  if (step>0 && target>=0) {
   long remaining=Math.max(0,target-vehicle.optLong("km"));
   int progress=(int)Math.round(100.0*Math.max(0.0,Math.min(1.0,1.0-remaining/(double)step)));
   ProgressBar meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
   meter.setMax(100);
   meter.setProgress(progress);
   meter.setProgressTintList(android.content.res.ColorStateList.valueOf(dark?0xffffd39a:0xff925a14));
   meter.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   panel.addView(meter,new LinearLayout.LayoutParams(-1,dp(8)));
  }
  text(panel, ReminderRules.summary(reminder), 13, secondary, false);
  java.time.LocalDate forecast=ReminderRules.estimate(reminder,vehicle,daily,now,zone);
  if(forecast!=null)text(panel,"По среднему пробегу — примерно "+forecast.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.uuuu")),13,secondary,false);
  panel.setOnClickListener(v -> reminders());
  Button done = actionButton("Записать выполнение", () -> event(-1, null, null, reminder), false);
  panel.addView(done);
 }

 String number(Number value) {
  java.text.NumberFormat format = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("ru"));
  format.setMaximumFractionDigits(2);
  return format.format(value);
 }

 int accentColor() { return accent; }
 int foregroundColor() { return foreground; }
 int secondaryColor() { return secondary; }

 private String defaultFuel() {
  String vehicleFuel = (car().optString("power") + " " + car().optString("engine"))
    .toLowerCase(java.util.Locale.forLanguageTag("ru"));
  if (vehicleFuel.contains("электр")) return "Электричество";
  if (vehicleFuel.contains("дизел")) return "Дизель";
  if (vehicleFuel.contains("газ") || vehicleFuel.contains("гбо")) return "Газ";
  return "Бензин";
 }

 void fuel(String type) {
  screen = 0;
  base(true);
  new FuelScreen(this, type).render();
 }

 void spending(boolean yearly, java.time.YearMonth month) {
  screen = 0;
  base(true);
  new SpendingScreen(this, yearly, month).render();
 }

 private void settings() {
  screen = 2;
  notebookSection = null;
  base(true);
  text(root,"МОЁ АВТО",12,accent,true);
  label("Ещё", 28);
  if (car() != null) {
   text(root,"Автомобиль",19,foreground,true);
   LinearLayout vehicleMenu=card();
   vehicleMenu.setPadding(dp(10),dp(6),dp(10),dp(6));
   menuRow(vehicleMenu,"Напоминания",this::reminders,R.drawable.ic_reminder);
   menuRow(vehicleMenu,"Предстоящие работы",this::plans,R.drawable.action_service);
   menuRow(vehicleMenu,"Напоминание о пробеге",()->new MileageEditor(this).configure(),R.drawable.nav_garage);
   for (NotebookEditor.Section section:NotebookEditor.Section.values()) {
    menuRow(vehicleMenu,section.title,()->notebook(section),
         section==NotebookEditor.Section.DOCUMENTS?R.drawable.nav_journal:R.drawable.action_service);
   }
   menuRow(vehicleMenu,"Статистика расходов",()->spending(false,java.time.YearMonth.now()),R.drawable.action_chart);
  }
  text(root,"Приложение",19,foreground,true);
  LinearLayout appMenu=card();
  appMenu.setPadding(dp(10),dp(6),dp(10),dp(6));
  menuRow(appMenu,"Резервная копия",this::backupScreen,R.drawable.action_backup);
  menuRow(appMenu,"Помощник",this::assistant,R.drawable.nav_more);
  menuRow(appMenu,"Оформление",this::chooseTheme,R.drawable.action_theme);
  menuRow(appMenu,"Проверить обновления в RuStore",()->openWebsite(
    "https://www.rustore.ru/catalog/app/ru.ant16300.moeavto"),R.drawable.nav_garage);
  menuRow(appMenu,"О приложении",this::showAbout,R.drawable.nav_journal);
 }

 private void backupScreen() {
  screen = 3;
  notebookSection = null;
  base(true);
  text(root,"ДАННЫЕ ПРИЛОЖЕНИЯ",12,accent,true);
  label("Резервная копия",28);
  LinearLayout status=card();
  text(status,"Последнее сохранение",16,foreground,true);
  text(status,backup.lastSaved(),15,secondary,false);
  text(status,"Гараж, журнал, напоминания, фото, PDF и настройки сохраняются в одном файле.",14,secondary,false);
  text(root,"Создать",19,foreground,true);
  action("Создать копию без пароля",backup::savePlain,true);
  button("Создать копию с паролем",backup::saveProtected);
  text(root,"Без пароля файл не зашифрован. Храните копию в надёжном месте вне телефона.",14,secondary,false);
  text(root,"Восстановить или проверить",19,foreground,true);
  LinearLayout actions=card();
  actions.setPadding(dp(10),dp(6),dp(10),dp(6));
  menuRow(actions,"Проверить копию",backup::verifyFile,R.drawable.action_backup);
  menuRow(actions,"Восстановить из файла",backup::restoreFile,R.drawable.nav_journal);
  text(root,"Проверка не меняет данные. Перед восстановлением покажем состав копии и спросим подтверждение замены.",14,secondary,false);
  button("Назад в раздел «Ещё»",this::settings);
 }

 void refreshBackupScreen() {
  if (screen == 3 && !isFinishing() && !isDestroyed()) backupScreen();
 }

 @Override public void onBackPressed() {
  if (screen == 3) settings();
  else super.onBackPressed();
 }

 private void menuRow(LinearLayout parent,String title,Runnable action,int resource) {
  Button row=actionButton(title,action,false);
  row.setTextSize(14);
  row.setPadding(dp(10),dp(7),dp(10),dp(7));
  android.graphics.drawable.Drawable icon=getDrawable(resource).mutate();
  icon.setTint(accent);
  row.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,null,null,null);
  row.setCompoundDrawablePadding(dp(12));
  parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
 }

 private void showAbout() {
  LinearLayout fields=new LinearLayout(this);
  fields.setOrientation(LinearLayout.VERTICAL);
  fields.setPadding(dp(20),dp(12),dp(20),dp(8));
  TextView info=text(fields,"Твой автомобиль под контролем\n\nВерсия "
      + getVersionName() + "\nРазработчик — Антон Ильинов\n\nЖурнал и фото хранятся на устройстве."
      + " Резервные копии сохраняются без пароля или с защитой по выбору. OCR выполняется на устройстве."
      + " Отчёт передаётся только после выбора приложения в меню отправки."
      + "\n\nВсе функции доступны бесплатно. Без рекламы и подписок.",15,foregroundColor(),false);
  info.setTextIsSelectable(true);
  if(!VehiclePhotos.sourceCredits(java.util.Collections.emptyList(),cars).isEmpty()){
   Button sources=new Button(this);sources.setText("Источники сохранённых изображений");
   sources.setOnClickListener(view->VehiclePhotos.showSources(this,cars));fields.addView(sources);
  }
  Button licenses=new Button(this);
  licenses.setText("Лицензии сторонних компонентов");
  licenses.setAllCaps(false);
  licenses.setOnClickListener(v->showThirdPartyNotices());
  fields.addView(licenses);
  ScrollView scroll=new ScrollView(this);scroll.addView(fields);
  new AlertDialog.Builder(this).setTitle("Моё авто").setView(scroll)
    .setNeutralButton("Конфиденциальность", (window, which) -> openWebsite(
      "https://github.com/ant16300/moe-avto/blob/main/docs/privacy.md"))
    .setNegativeButton("Связаться", (window, which) -> openWebsite(
      "https://github.com/ant16300/moe-avto/issues"))
    .setPositiveButton("Закрыть", null).show();
 }

 private void showThirdPartyNotices(){
  try(java.io.InputStream input=getAssets().open("licenses/THIRD_PARTY_NOTICES.txt");
      java.io.ByteArrayOutputStream output=new java.io.ByteArrayOutputStream()){
   byte[] buffer=new byte[4096];int count;
   while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
   LinearLayout fields=fields();
   TextView body=text(fields,output.toString("UTF-8"),14,foreground,false);
   body.setTextIsSelectable(true);
   ScrollView scroll=new ScrollView(this);scroll.addView(fields);
   new AlertDialog.Builder(this).setTitle("Лицензии сторонних компонентов")
       .setView(scroll).setPositiveButton("Закрыть",null).show();
  }catch(java.io.IOException error){
   Toast.makeText(this,"Не удалось открыть сведения о лицензиях",Toast.LENGTH_LONG).show();
  }
 }

 private void openWebsite(String url) {
  try {
   startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
  } catch (ActivityNotFoundException error) {
   Toast.makeText(this, "На устройстве нет приложения для открытия ссылки", Toast.LENGTH_LONG).show();
  }
 }

 private void assistant() {
  screen = 2;
  base(true);
  new VehicleAssistant(this).render();
 }

 private String getVersionName() {
  try {
   return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
  } catch (android.content.pm.PackageManager.NameNotFoundException error) {
   throw new IllegalStateException(error);
  }
 }

 private void showReminders() {
  JSONObject reminder = ReminderRules.next(notebook, car());
  LinearLayout reminderCard = card();
  text(reminderCard, "Ближайшее напоминание", 17, secondary, false);
  if (reminder == null) {
   text(reminderCard, "Напоминаний пока нет", 18, foreground, true);
  } else {
   text(reminderCard, reminder.optString("title"), 19, foreground, true);
   text(reminderCard, ReminderRules.summary(reminder), 15, secondary, false);
  }
  button("Напоминания", this::reminders);
 }

 void notebook(NotebookEditor.Section section) {
  screen = 2;
  notebookSection = section;
  base(true);
  if (section == NotebookEditor.Section.DOCUMENTS) {
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  }
  label(section.title, 30);
  button("Назад", this::settings);
  if (car() != null) new NotebookEditor(this, section).render();
 }

 void photoActions(JSONObject record, String kind, Runnable refresh) {
  if (!record.has(PhotoSupport.KEY)) {
   pickPhoto(kind, record.optString("id"));
   return;
  }
  JSONObject credit = "car".equals(kind) ? record.optJSONObject(VehiclePhotos.CREDIT) : null;
  boolean hasCredit = credit != null;
  String[] photoOptions = hasCredit
    ? new String[]{"Посмотреть", "Заменить", "Удалить", "Сведения об изображении"}
    : new String[]{"Посмотреть", "Заменить", "Удалить"};
  new AlertDialog.Builder(this).setTitle("Фото")
    .setItems(photoOptions, (dialog, option) -> {
     if (option == 0) PhotoSupport.preview(this, record);
     else if (option == 1) pickPhoto(kind, record.optString("id"));
     else if (option == 3 && hasCredit) VehiclePhotos.showCredit(this,credit);
     else if (option == 2 && persist(() -> { record.remove(PhotoSupport.KEY); if ("car".equals(kind)) { record.remove("headlightRegions"); record.remove(VehiclePhotos.CREDIT); } })) refresh.run();
    }).show();
 }

 void plans() {
  notebookSection=null;
  screen=2;
  base(true);
  label("Предстоящие работы",30);
  button("Назад",this::settings);
  if(car()!=null)new WorkPlanEditor(this).render();
 }

 void finishPlan(JSONObject plan) {
  event(-1,null,null,plan);
 }

 void reminders() {
  notebookSection=null;
  screen = 2;
  base(true);
  showingReminders=true;
  label("Напоминания", 30);
  button("Назад", this::settings);
  if (car() != null) {
   boolean timed=false;
   for (int i=0;i<notebook.length();i++) {
    JSONObject note=notebook.optJSONObject(i);
    if (ReminderRules.active(note) && note.has("date")) { timed=true; break; }
   }
   ReminderPermissions.renderStatus(this,timed);
   new ReminderEditor(this).render();
  }
 }

 private void chooseTheme() {
  String[] keys = {"system", "light", "dark"};
  int selectedTheme = java.util.Arrays.asList(keys).indexOf(theme);
  new AlertDialog.Builder(this).setTitle("Оформление")
    .setSingleChoiceItems(new String[]{"Как в системе", "Светлая", "Тёмная"}, selectedTheme,
      (dialog, index) -> {
       if (persist(() -> theme = keys[index])) {
        dialog.dismiss();
        recreate();
       }
      }).setNegativeButton("Отмена", null).show();
 }

 EditText field(LinearLayout l,String hint,boolean numeric){EditText e=new EditText(this);e.setHint(hint);e.setSingleLine(true);if(numeric)e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);l.addView(e);return e;}
 LinearLayout fields(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(20),dp(8),dp(20),dp(8));return l;}
 private void manageCar() {
  JSONObject vehicle = car();
  new AlertDialog.Builder(this).setTitle(vehicle.optString("name"))
    .setItems(new String[]{"Редактировать", "Удалить автомобиль"}, (dialog, index) -> {
     if (index == 0) {
      editCar(selected);
      return;
     }
     new AlertDialog.Builder(this).setTitle("Удалить автомобиль?")
       .setMessage("Журнал, документы, запчасти, шины и напоминания этого автомобиля будут удалены.")
       .setNegativeButton("Отмена", null)
       .setPositiveButton("Удалить", (confirm, which) -> {
        String id = vehicle.optString("id");
        if (persist(() -> {
         removeForVehicle(events, id);
         removeForVehicle(notebook, id);
         cars.remove(selected);
         selected = Math.max(0, Math.min(selected, cars.length() - 1));
        })) show();
       }).show();
    }).show();
 }

 private static void removeForVehicle(JSONArray records, String id) {
  for (int i = records.length() - 1; i >= 0; i--) {
   if (id.equals(records.optJSONObject(i).optString("car"))) records.remove(i);
  }
 }

 void addCar() {
  editCar(-1);
 }

 void editCar(int index) {
  editCar(index, null);
 }

 private void editCar(int index, String recognizedMileage) {
  JSONObject existing = cars.optJSONObject(index);
  LinearLayout fields = fields();
  EditText name = field(fields, "Марка и модель", false);
  name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
  EditText km = field(fields, "Пробег, км", true);
  km.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  Spinner type = new Spinner(this);
  String[] types = {"Легковой", "Грузовой", "Мотоцикл", "Прицеп"};
  type.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, types));
  fields.addView(type);
  EditText hours = field(fields, "Моточасы, если известны", true);
  hours.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  EditText year = field(fields, "Год выпуска", true);
  year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  text(fields,"Тип кузова",13,secondary,false);
  Spinner body=new Spinner(this);
  body.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,VehiclePhotos.BODY_TYPES));
  body.setSelection(existing==null?0:Math.max(0,java.util.Arrays.asList(VehiclePhotos.BODY_TYPES).indexOf(existing.optString("bodyType"))));
  fields.addView(body);
  EditText vin = field(fields, "VIN", false);
  EditText number = field(fields, "Госномер", false);
  EditText engine = field(fields, "Двигатель", false);
  String[] powers = {"Не указано", "Бензин", "Дизель", "ГБО", "Гибрид", "Электричество"};
  Spinner power = new Spinner(this);
  power.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, powers));
  fields.addView(power);
  EditText transmission = field(fields, "Коробка передач", false);
  if (existing != null) {
   type.setSelection(Math.max(0, java.util.Arrays.asList(types).indexOf(existing.optString("type"))));
   hours.setText(existing.optString("hours"));
   year.setText(existing.optString("year"));
   vin.setText(existing.optString("vin"));
   number.setText(existing.optString("plate"));
   engine.setText(existing.optString("engine"));
   power.setSelection(Math.max(0, java.util.Arrays.asList(powers).indexOf(existing.optString("power"))));
   transmission.setText(existing.optString("transmission"));
   name.setText(existing.optString("name"));
   km.setText(existing.optString("km"));
  }
  if (recognizedMileage != null) km.setText(recognizedMileage);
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
     long engineHours;
     try {
      String raw = hours.getText().toString().trim();
      engineHours = raw.isEmpty() ? -1 : Long.parseLong(raw);
      if (!raw.isEmpty() && engineHours < 0) throw new NumberFormatException();
     } catch (NumberFormatException error) {
      hours.setError("Проверьте моточасы");
      return;
     }
     String productionYear = year.getText().toString().trim();
     if (!productionYear.isEmpty() && (!productionYear.matches("[0-9]{4}")
       || Integer.parseInt(productionYear) < 1886
       || Integer.parseInt(productionYear) > java.time.Year.now().getValue() + 1)) {
      year.setError("Проверьте год выпуска");
      return;
     }
     String bodyType=body.getSelectedItemPosition()==0?"":body.getSelectedItem().toString();
     String vehicleType=type.getSelectedItem().toString();
     boolean identityChanged=existing==null||!model.equals(existing.optString("name"))||
       !productionYear.equals(existing.optString("year"))||!bodyType.equals(existing.optString("bodyType"))||
       !vehicleType.equals(existing.optString("type"));
     if (persist(() -> {
      JSONObject updated = existing == null ? new JSONObject() : new JSONObject(existing.toString());
      if(existing!=null && updated.has(VehiclePhotos.CREDIT) && identityChanged) {
       updated.remove(VehiclePhotos.CREDIT);updated.remove(PhotoSupport.KEY);updated.remove("headlightRegions");
      }
      updated.put("name", model);
      updated.put("type", vehicleType);
      updated.put("year", productionYear);
      if(bodyType.isEmpty())updated.remove("bodyType");else updated.put("bodyType",bodyType);
      // Preserve any legacy body metadata in existing records for backup compatibility.
      if (engineHours < 0) updated.remove("hours");
      else updated.put("hours", engineHours);
      updated.put("vin", vin.getText().toString().trim());
      updated.put("plate", number.getText().toString().trim());
      updated.put("engine", engine.getText().toString().trim());
      if (power.getSelectedItemPosition() == 0) updated.remove("power");
      else updated.put("power", power.getSelectedItem().toString());
      updated.put("transmission", transmission.getText().toString().trim());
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
       // The dashboard offers a personal photo; never prompt for stock images.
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

 private LinearLayout metricCard(LinearLayout row, boolean stacked) {
  LinearLayout box = new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setPadding(dp(12),dp(13),dp(12),dp(10));
  box.setBackground(surface(panel,18,false));
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(stacked?-1:0,stacked?-2:-1,stacked?0:1);
  if (!stacked && row.getChildCount()>0) params.setMarginStart(dp(8));
  if (stacked) params.bottomMargin=dp(8);
  row.addView(box,params);
  return box;
 }

 private void showDashboardMetrics(JSONObject vehicle,String fuelType) {
  java.util.Map<String,FuelStatistics.Result> summaries=FuelStatistics.recent(events,vehicle.optString("id"));
  boolean stacked=getResources().getConfiguration().fontScale>1.15f
      || getResources().getConfiguration().screenWidthDp<360 || summaries.size()>1;
  LinearLayout metrics=new LinearLayout(this);
  metrics.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
  metrics.setBaselineAligned(false);
  LinearLayout.LayoutParams metricsParams=new LinearLayout.LayoutParams(-1,-2);
  metricsParams.bottomMargin=dp(12);
  root.addView(metrics,metricsParams);
  LinearLayout consumption=metricCard(metrics,stacked);
  showFuel(vehicle,summaries,consumption);
  Button fuelDetails=actionButton("Расход",()->fuel(fuelType),false);
  fuelDetails.setTextColor(accent);
  fuelDetails.setGravity(Gravity.CENTER);
  fuelDetails.setBackground(surface(dark?0xff264238:0xffd5eee3,12,true));
  consumption.addView(fuelDetails);
  java.time.ZoneId zone=java.time.ZoneId.systemDefault();
  java.time.YearMonth month=java.time.YearMonth.now(zone);
  double total=0,fuelTotal=0;
  for (int i=0;i<events.length();i++) {
   JSONObject record=events.optJSONObject(i);
   if (!belongsToCar(record) || !month.equals(java.time.YearMonth.from(
       java.time.Instant.ofEpochMilli(record.optLong("time")).atZone(zone)))) continue;
   total+=record.optDouble("cost",0);
   if ("Заправка".equals(record.optString("type"))) fuelTotal+=record.optDouble("cost",0);
  }
  final LinearLayout spending=metricCard(metrics,stacked);
  text(spending,"Расходы за месяц",13,secondary,false);
  text(spending,number(total)+" ₽",22,foreground,true);
  text(spending,"Топливо и зарядка: "+number(fuelTotal)+" ₽",12,secondary,false);
  spending.setOnClickListener(v->spending(false,month));
  button("Статистика расходов",()->spending(false,month));
 }

 private void showFuel(JSONObject vehicle, java.util.Map<String,FuelStatistics.Result> summaries,
       LinearLayout consumption) {
  String id=vehicle.optString("id");
  text(consumption,"Средний расход",13,secondary,false);
  if(summaries.isEmpty()){
   text(consumption,"Пока недостаточно данных",15,foreground,true);
   text(consumption,"Нужны две полные заправки с разным пробегом.",13,secondary,false);
   consumption.setOnClickListener(v->fuel(defaultFuel()));
   return;
  }
  java.util.Map<String,java.util.List<FuelStatistics.Cycle>> cycles=FuelStatistics.cycles(events,id);
  for(java.util.Map.Entry<String,FuelStatistics.Result> entry:summaries.entrySet()){
   String kind=entry.getKey();
   FuelStatistics.Result result=entry.getValue();
   boolean electric="Электричество".equals(kind);
   text(consumption,kind,12,secondary,false);
   text(consumption,number(result.quantityPer100Km)+(electric?" кВт·ч/100 км":" л/100 км"),20,foreground,true);
   text(consumption,"Завершённых циклов: "+result.count+" из 3 · "+number(result.costPerKm)+" ₽/км",13,secondary,false);
   Integer change=FuelStatistics.changePercent(cycles.get(kind));
   if(change!=null && change>=15)text(consumption,"Расход вырос на "+change+"% относительно предыдущих 3 циклов",13,secondary,false);
  }
  consumption.setOnClickListener(v->fuel(defaultFuel()));
 }

 private static final String[] TYPES = {"ТО", "Ремонт", "Заправка", "Запчасти",
   "Страховка", "Налоги", "Парковка", "Мойка", "Штраф", "Прочее", "Своя категория"};

 void event(int index) {
  event(index, null, null);
 }

 private void event(int index, PhotoRecognition.Result recognized, String presetFuel) {
  event(index, recognized, presetFuel, null);
 }

 private void event(int index, PhotoRecognition.Result recognized, String presetFuel, JSONObject reminder) {
  JSONObject existing = events.optJSONObject(index);
  LinearLayout fields = fields();
  Spinner type = new Spinner(this);
  type.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, TYPES));
  fields.addView(type);
  EditText description = field(fields, "Описание", false);
  description.setSingleLine(false);
  description.setMaxLines(8);
  EditText km = field(fields, "Пробег, км", true);
  km.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  EditText cost = field(fields, "Общая стоимость, ₽", true);
  EditText customCategory = field(fields, "Своя категория", false);
  customCategory.setVisibility(View.GONE);
  LinearLayout serviceFields = new LinearLayout(this);
  serviceFields.setOrientation(LinearLayout.VERTICAL);
  fields.addView(serviceFields);
  EditText service = field(serviceFields, "Автосервис", false);
  EditText phone = field(serviceFields, "Контакты сервиса", false);
  EditText labor = field(serviceFields, "Стоимость работ, ₽", true);
  EditText parts = field(serviceFields, "Стоимость запчастей, ₽", true);
  LinearLayout fuelFields = new LinearLayout(this);
  fuelFields.setOrientation(LinearLayout.VERTICAL);
  fields.addView(fuelFields);
  Spinner fuel = new Spinner(this);
  fuel.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, FuelStatistics.FUELS));
  fuelFields.addView(fuel);
  String initialFuel = presetFuel == null ? defaultFuel() : presetFuel;
  fuel.setSelection(java.util.Arrays.asList(FuelStatistics.FUELS).indexOf(initialFuel));
  if (presetFuel != null) type.setSelection(java.util.Arrays.asList(TYPES).indexOf("Заправка"));
  EditText quantity = field(fuelFields, "Количество, л или кВт·ч", true);
  EditText unitPrice = field(fuelFields, "Цена за литр или кВт·ч (необязательно)", true);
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
    String category = parent.getItemAtPosition(position).toString();
    fuelFields.setVisibility("Заправка".equals(category) ? View.VISIBLE : View.GONE);
    serviceFields.setVisibility("ТО".equals(category) || "Ремонт".equals(category) ? View.VISIBLE : View.GONE);
    customCategory.setVisibility("Своя категория".equals(category) ? View.VISIBLE : View.GONE);
   }
   @Override public void onNothingSelected(AdapterView<?> parent) {
    fuelFields.setVisibility(View.GONE);
   }
  });
  fuelFields.setVisibility(View.GONE);
  serviceFields.setVisibility(View.VISIBLE);
  final java.time.format.DateTimeFormatter dates = java.time.format.DateTimeFormatter
    .ofPattern("dd.MM.uuuu", java.util.Locale.ROOT)
    .withResolverStyle(java.time.format.ResolverStyle.STRICT);
  EditText date = field(fields, "Дата, ДД.ММ.ГГГГ", false);
  Button calendar = new Button(this);
  calendar.setText("Выбрать дату в календаре");
  calendar.setAllCaps(false);
  calendar.setOnClickListener(v -> {
   java.time.LocalDate initial;
   try {
    initial = java.time.LocalDate.parse(date.getText().toString().trim(), dates);
   } catch (java.time.DateTimeException error) {
    initial = java.time.LocalDate.now();
   }
   new DatePickerDialog(this, (picker, year, month, day) -> date.setText(
     java.time.LocalDate.of(year, month + 1, day).format(dates)), initial.getYear(),
     initial.getMonthValue() - 1, initial.getDayOfMonth()).show();
  });
  fields.addView(calendar);
  java.time.ZoneId zone = java.time.ZoneId.systemDefault();
  date.setText((existing == null ? java.time.LocalDate.now(zone)
    : java.time.Instant.ofEpochMilli(existing.optLong("time")).atZone(zone).toLocalDate()).format(dates));
  km.setText(Long.toString(existing == null ? car().optLong("km") : existing.optLong("km")));
  if (existing != null) {
   int selectedType = java.util.Arrays.asList(TYPES).indexOf(existing.optString("type"));
   type.setSelection(selectedType < 0 ? TYPES.length - 1 : selectedType);
   if (selectedType < 0) customCategory.setText(existing.optString("type"));
   service.setText(existing.optString("service"));
   phone.setText(existing.optString("serviceContact"));
   labor.setText(existing.optString("laborCost"));
   parts.setText(existing.optString("partsCost"));
   description.setText(existing.optString("description"));
   cost.setText(existing.optString("cost"));
   int fuelType = java.util.Arrays.asList(FuelStatistics.FUELS).indexOf(existing.optString("fuel"));
   fuel.setSelection(Math.max(0, fuelType));
   quantity.setText(existing.optString("quantity"));
   full.setChecked(existing.optBoolean("full"));
  }
  final boolean plannedWork=WorkPlans.isPlan(reminder);
  if (reminder != null) {
   if(plannedWork){
    type.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"ТО","Ремонт"}));
    type.setSelection("Ремонт".equals(reminder.optString("category"))?1:0);
    String list=reminder.optString("details");
    description.setText(reminder.optString("title")+(list.isEmpty()?"":"\nДетали: "+list));
    cost.setText("");
   }else{
    type.setSelection(java.util.Arrays.asList(TYPES).indexOf("ТО"));
    description.setText(reminder.optString("title"));
    cost.setText("0");
   }
  }
  if (recognized != null) {
   description.setText(recognized.text);
   cost.setText(recognized.amount);
   if (!recognized.date.isEmpty()) date.setText(recognized.date);
  }
  String title = existing != null ? "Редактировать событие"
    : reminder != null ? "Записать выполнение" : presetFuel == null ? "Событие" : "Электричество".equals(presetFuel) ? "Зарядка" : "Заправка";
  if (existing == null && recognized == null) {
   Button scan = new Button(this);
   scan.setText("Распознать фото чека");
   scan.setAllCaps(false);
   fuelFields.addView(scan);
   scan.setOnClickListener(v -> {
    // Reopen the quick form with OCR values after the document is reviewed.
    if (cost.length() > 0 || quantity.length() > 0 || unitPrice.length() > 0
        || description.length() > 0 || full.isChecked()
        || !Long.toString(car().optLong("km")).contentEquals(km.getText())
        || !java.time.LocalDate.now(zone).format(dates).contentEquals(date.getText())) {
     Toast.makeText(this, "Чтобы не потерять введённое, распознавайте чек перед заполнением", Toast.LENGTH_LONG).show();
     return;
    }
    receiptFuel = fuel.getSelectedItem().toString();
    recognitionCar = car().optString("id");
    recognitionType = 0;
    try {
     startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
         .addCategory(Intent.CATEGORY_OPENABLE), RECOGNIZE_PHOTO);
     ((AlertDialog) fields.getTag()).dismiss();
    } catch (ActivityNotFoundException error) {
     receiptFuel = null;
     Toast.makeText(this, "Системный выбор фото недоступен", Toast.LENGTH_LONG).show();
    }
   });
  }
  AlertDialog dialog = editor(title, fields);
  fields.setTag(dialog);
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
     String typeName = type.getSelectedItem().toString();
     boolean serviceEvent = "ТО".equals(typeName) || "Ремонт".equals(typeName);
     String category = "Своя категория".equals(typeName) ? customCategory.getText().toString().trim() : typeName;
     if (category.isEmpty() || ("Своя категория".equals(typeName)
         && java.util.Arrays.asList(TYPES).contains(category))) {
      customCategory.setError("Укажите отдельное название категории");
      return;
     }
     java.math.BigDecimal laborCost;
     java.math.BigDecimal partsCost;
     try {
      laborCost = serviceEvent && labor.length() > 0 ? asDecimal(labor) : null;
      partsCost = serviceEvent && parts.length() > 0 ? asDecimal(parts) : null;
     } catch (NumberFormatException error) {
      labor.setError("Проверьте стоимость работ и запчастей");
      return;
     }
     boolean isFill = "Заправка".equals(category);
     if (isFill && unitPrice.length() > 0 && (cost.length() == 0 || quantity.length() == 0)) {
      try {
       java.math.BigDecimal unit = asDecimal(unitPrice);
       if (unit.signum() <= 0) throw new NumberFormatException();
       if (cost.length() == 0 && quantity.length() > 0) {
        cost.setText(asDecimal(quantity).multiply(unit).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
       } else if (quantity.length() == 0 && cost.length() > 0) {
        quantity.setText(asDecimal(cost).divide(unit, 3, java.math.RoundingMode.HALF_UP).toPlainString());
       }
      } catch (NumberFormatException error) {
       unitPrice.setError("Проверьте цену, количество и сумму");
       return;
      }
     }
     double price;
     try {
      if (laborCost != null || partsCost != null) {
       price = (laborCost == null ? java.math.BigDecimal.ZERO : laborCost)
         .add(partsCost == null ? java.math.BigDecimal.ZERO : partsCost).doubleValue();
      } else {
       price = asDecimal(cost).doubleValue();
      }
     } catch (NumberFormatException error) {
      cost.setError("Укажите неотрицательную стоимость");
      return;
     }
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
      if (!updated.has("id")) updated.put("id", java.util.UUID.randomUUID().toString());
      updated.put("car", car().optString("id"));
      updated.put("type", category);
      if (serviceEvent) {
       updated.put("service", service.getText().toString().trim());
       updated.put("serviceContact", phone.getText().toString().trim());
       updated.put("laborCost", laborCost == null ? null : laborCost.stripTrailingZeros().toPlainString());
       updated.put("partsCost", partsCost == null ? null : partsCost.stripTrailingZeros().toPlainString());
      } else {
       updated.remove("service");
       updated.remove("serviceContact");
       updated.remove("laborCost");
       updated.remove("partsCost");
      }
      updated.put("description", description.getText().toString().trim());
      updated.put("km", mileage);
      updated.put("cost", price);
      updated.put("time", time);
      if (recognized != null) updated.put(PhotoSupport.KEY, recognized.image);
      if (volume != null) {
       updated.put("fuel", fuel.getSelectedItem().toString());
       updated.put("quantity", volume);
       updated.put("full", full.isChecked());
      } else {
       updated.remove("fuel");
       updated.remove("quantity");
       updated.remove("full");
      }
      if(plannedWork){
       WorkPlans.consume(notebook,events,car(),reminder.optString("id"),updated);
      }else if (existing == null) events.put(updated);
      else events.put(index, updated);
      car().put("km", Math.max(mileage, car().optLong("km")));
      if (reminder != null && !plannedWork) {
       int noteIndex = -1;
       for (int i = 0; i < notebook.length(); i++) {
        JSONObject note = notebook.optJSONObject(i);
        if (note != null && note.optString("id").equals(reminder.optString("id"))
            && note.optString("car").equals(car().optString("id")) && ReminderRules.active(note)) {
         noteIndex = i;
         break;
        }
       }
       if (noteIndex < 0) throw new IllegalStateException("Reminder no longer active");
       JSONObject serviceCar=car();
       if("Замена масла".equalsIgnoreCase(reminder.optString("title").trim())){
        serviceCar=new JSONObject(car().toString()).put("km",mileage);
       }
       notebook.put(noteIndex, ReminderRules.complete(reminder, serviceCar, System.currentTimeMillis()));
      }
     })) {
      dialog.dismiss();
      if (existing == null) show();
      else history();
     }
    }));
  dialog.show();
 }

 java.math.BigDecimal asDecimal(EditText field) {
  String text = field.getText().toString().trim().replace(',', '.');
  if (!text.matches("[0-9]{1,14}(\\.[0-9]{1,6})?")) throw new NumberFormatException();
  return new java.math.BigDecimal(text);
 }

 AlertDialog editor(String title, LinearLayout fields) {
  ScrollView scroll = new ScrollView(this);
  scroll.addView(fields);
  return new AlertDialog.Builder(this).setTitle(title).setView(scroll)
    .setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create();
 }

 interface Change {
  void apply() throws JSONException;
 }

 boolean persist(Change change) {
  try {
   change.apply();
   store.save(new GarageStore.Snapshot(cars, events, selected, theme, notebook));
   ReminderReceiver.refresh(this);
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
  screen = 1;
  base(true);
  text(root,"МОЁ АВТО",12,accent,true);
  label("Журнал", 28);
  if (car() == null) {
   label("Добавьте автомобиль, чтобы вести журнал", 17);
   button("Добавить автомобиль", this::addCar);
   return;
  }
  action("Добавить событие", () -> event(-1), true);
  java.util.Set<String> categories = new java.util.TreeSet<>();
  for (int i = 0; i < events.length(); i++) {
   JSONObject record = events.optJSONObject(i);
   if (belongsToCar(record)) categories.add(record.optString("type"));
  }
  if (!categories.contains(journalCategory)) journalCategory = "";
  LinearLayout toolbar = root;
  if (!categories.isEmpty()) {
   SearchView search = new SearchView(this);
   search.setIconifiedByDefault(false);
   search.setQueryHint("Поиск по журналу");
   search.setQuery(journalQuery, false);
   search.setBackground(surface(panel,14,false));
   toolbar.addView(search);
   LinearLayout filters=new LinearLayout(this);
   toolbar.addView(filters);
   dashboardShortcut(filters,journalCategory.isEmpty()?"Все категории":journalCategory,
       ()->chooseJournalCategory(categories),false,0);
   dashboardShortcut(filters,newestFirst?"Сначала новые":"Сначала старые",()->{
    newestFirst=!newestFirst;
    history();
   },false,0);
   fitDashboardShortcuts(filters);
   journalActions();
   LinearLayout matches = new LinearLayout(this);
   matches.setOrientation(LinearLayout.VERTICAL);
   toolbar.addView(matches);
   java.util.Map<Integer, Long> distances = JournalIntervals.calculate(events, car().optString("id"));
   renderJournalRows(matches, distances);
   search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
    @Override public boolean onQueryTextSubmit(String query) {
     search.clearFocus();
     return true;
    }
    @Override public boolean onQueryTextChange(String query) {
     journalQuery = query;
     renderJournalRows(matches, distances);
     return true;
    }
   });
   search.clearFocus();
  } else {
   journalActions();
   label("История пока пуста", 18);
  }
 }

 private void journalActions() {
  LinearLayout actions=new LinearLayout(this);
  root.addView(actions);
  dashboardShortcut(actions,"Распознать фото",this::chooseRecognition,false,0);
  dashboardShortcut(actions,"Поделиться отчётом",this::chooseReport,false,0);
  fitDashboardShortcuts(actions);
  Button plans=actionButton("Предстоящие работы",this::plans,false);
  plans.setTextColor(accent);
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
  params.bottomMargin=dp(8);
  root.addView(plans,params);
 }

 private void chooseJournalCategory(java.util.Set<String> categories) {
  java.util.List<String> values = new java.util.ArrayList<>();
  values.add("Все категории");
  values.addAll(categories);
  new AlertDialog.Builder(this).setTitle("Категория")
    .setSingleChoiceItems(values.toArray(new String[0]), journalCategory.isEmpty() ? 0 : values.indexOf(journalCategory),
      (dialog, position) -> {
       journalCategory = position == 0 ? "" : values.get(position);
       dialog.dismiss();
       history();
      }).setNegativeButton("Отмена", null).show();
 }

 private void renderJournalRows(LinearLayout container, java.util.Map<Integer, Long> distances) {
  container.removeAllViews();
  LinearLayout screenRoot = root;
  root = container;
  try {
   java.util.List<Integer> matching = new java.util.ArrayList<>();
   String query = searchText(journalQuery);
   for (int i = events.length() - 1; i >= 0; i--) {
    JSONObject record = events.optJSONObject(i);
    if (!belongsToCar(record) || (!journalCategory.isEmpty() && !journalCategory.equals(record.optString("type")))) continue;
    if (searchText(record.optString("type") + " " + record.optString("description") + " "
       + record.optString("service") + " " + record.optString("fuel")).contains(query)) matching.add(i);
   }
   java.util.Comparator<Integer> chronology = java.util.Comparator.comparingLong(index ->
     events.optJSONObject(index).optLong("time"));
   matching.sort(newestFirst ? chronology.reversed() : chronology);
   java.text.DateFormat date = java.text.DateFormat.getDateInstance(
     java.text.DateFormat.MEDIUM, java.util.Locale.forLanguageTag("ru"));
   String previousDate=null;
   LinearLayout dayGroup=null;
   for (int index : matching) {
    JSONObject record = events.optJSONObject(index);
    String dateLabel=date.format(new java.util.Date(record.optLong("time")));
    if (!dateLabel.equals(previousDate)) {
     text(container,dateLabel,13,secondary,true);
     dayGroup=card();
     dayGroup.setPadding(dp(6),dp(4),dp(6),dp(4));
     previousDate=dateLabel;
    }
    String title = record.optString("type") + " · " + date.format(new java.util.Date(record.optLong("time")));
    String fuel = record.optString("fuel");
    String fill = fuel.isEmpty() ? "" : fuel + " · " + record.optString("quantity")
      + ("Электричество".equals(fuel) ? " кВт·ч" : " л")
      + (record.optBoolean("full") ? " · полная\n" : " · частичная\n");
    if (!fuel.isEmpty()) {
     java.math.BigDecimal quantity = new java.math.BigDecimal(record.optString("quantity"));
     if (quantity.signum() > 0) {
      java.math.BigDecimal rate = java.math.BigDecimal.valueOf(record.optDouble("cost"))
        .divide(quantity, 2, java.math.RoundingMode.HALF_UP);
      fill += number(rate) + ("Электричество".equals(fuel) ? " ₽/кВт·ч\n" : " ₽/л\n");
     }
    }
    String service = record.optString("service");
    String description = record.optString("description");
    if (description.length() > 180) description = description.substring(0, 180) + "…";
    Long distance = distances.get(index);
    String interval = "";
    if (distance != null) {
     String relation = fuel.isEmpty() ? "После аналогичной записи"
       : "Электричество".equals(fuel) ? "После предыдущей зарядки" : "После заправки тем же топливом";
     interval = "\n" + relation + " · " + number(distance) + " км";
    }
    int pdfCount=PdfAttachments.list(notebook,record.optString("car"),record.optString("id")).size();
    if(pdfCount>0)interval+="\nPDF: "+pdfCount;
    if(record.has(PhotoSupport.KEY))interval+="\nЕсть фото";
    String details=title + "\n" + fill + (service.isEmpty() ? "" : service + "\n")
       + (description.isEmpty() ? "" : description + "\n") + number(record.optLong("km"))
       + " км" + (MileageRules.isReading(record) ? "" : " · " + number(record.optDouble("cost")) + " ₽") + interval;
    Button entry=actionButton(details,()->eventActions(index,title),false);
    entry.setTextSize(14);
    android.text.SpannableString styled=new android.text.SpannableString(details);
    styled.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),0,title.length(),
       android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    styled.setSpan(new android.text.style.ForegroundColorSpan(secondary),title.length(),details.length(),
       android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    entry.setText(styled);
    int iconRes=!fuel.isEmpty()?R.drawable.action_fuel:
       "ТО".equals(record.optString("type"))||"Ремонт".equals(record.optString("type"))
          ?R.drawable.action_service:R.drawable.nav_journal;
    android.graphics.drawable.Drawable icon=getDrawable(iconRes).mutate();
    icon.setTint(accent);
    entry.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,null,null,null);
    entry.setCompoundDrawablePadding(dp(10));
    entry.setPadding(dp(10),dp(10),dp(10),dp(10));
    if (dayGroup.getChildCount()>0) {
     View divider=new View(this);
     divider.setBackgroundColor(dark?0xff314344:0xffdce7e3);
     dayGroup.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    dayGroup.addView(entry,new LinearLayout.LayoutParams(-1,-2));
   }
   if (matching.isEmpty()) label("Совпадений нет", 18);
  } finally {
   root = screenRoot;
  }
 }

 private static String searchText(String value) {
  return value.trim().toLowerCase(java.util.Locale.forLanguageTag("ru")).replace('ё', 'е');
 }

 private void chooseReport() {
  VehicleReport.Scope[] scopes = VehicleReport.Scope.values();
  String[] labels = new String[scopes.length];
  for (int i = 0; i < scopes.length; i++) labels[i] = scopes[i].title;
  new AlertDialog.Builder(this).setTitle("Что включить в отчёт?")
    .setItems(labels, (dialog, index) -> {
     if(scopes[index]==VehicleReport.Scope.BUYER)chooseBuyerFields();
     else chooseReportFormat(scopes[index]);
    })
    .setNegativeButton("Отмена", null).show();
 }

 private void chooseReportFormat(VehicleReport.Scope scope) {
  new AlertDialog.Builder(this).setTitle("Формат отчёта")
    .setItems(new String[]{"PDF", "CSV"}, (dialog, format) -> new AlertDialog.Builder(this)
      .setTitle("Данные в отчёте")
      .setItems(new String[]{"Без названия, заметок и сервиса", "С названием, заметками и сервисом"},
        (selection, privacy) -> shareReport(scope, format == 0, privacy == 0))
      .setNegativeButton("Отмена", null).show())
    .setNegativeButton("Отмена", null).show();
 }

 private void chooseBuyerFields(){
  chooseBuyerFields(VehicleReport.BuyerFields.defaults(),car()==null?"":car().optString("id"));
 }

 void chooseBuyerFields(VehicleReport.BuyerFields selection,String carId){
  JSONObject vehicle=car();
  if(vehicle==null||!carId.equals(vehicle.optString("id")))return;
  LinearLayout fields=fields();
  text(fields,"Даты и виды работ включаются всегда. VIN, госномер, контакты, документы и вложения отдельно не передаются.",14,secondary,false);
  String[] names={"Название автомобиля","Пробег","Описание работ","Название автосервиса","Стоимость работ"};
  CheckBox[] checks=new CheckBox[names.length];
  boolean[] initial={selection.name,selection.mileage,selection.description,selection.service,selection.prices};
  for(int i=0;i<names.length;i++){
   checks[i]=new CheckBox(this);
   checks[i].setText(names[i]);
   checks[i].setChecked(initial[i]);
   checks[i].setPaintFlags(checks[i].getPaintFlags() & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
   checks[i].setTextColor(foreground);
   fields.addView(checks[i]);
  }
  text(fields,"Описание и название сервиса могут содержать личные сведения. Проверьте их перед отправкой.",13,secondary,false);
  AlertDialog dialog=editor("История для покупателя",fields);
  dialog.setOnShowListener(ignored->{
   Button next=dialog.getButton(DialogInterface.BUTTON_POSITIVE);
   // Keep the action bar on one line even on narrow screens with large fonts.
   next.setText("Просмотр");
   next.setAllCaps(false);
   dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setAllCaps(false);
   next.setOnClickListener(v->{
    if(car()==null||!carId.equals(car().optString("id"))){dialog.dismiss();return;}
    VehicleReport.BuyerFields chosen=new VehicleReport.BuyerFields(
        checks[0].isChecked(),checks[1].isChecked(),checks[2].isChecked(),checks[3].isChecked(),checks[4].isChecked());
    VehicleReport report=new VehicleReport(car(),events,chosen);
    dialog.dismiss();
    previewBuyerReport(report,chosen,carId);
   });
  });
  dialog.show();
 }

 private void previewBuyerReport(VehicleReport report,VehicleReport.BuyerFields chosen,String carId){
  LinearLayout fields=fields();
  Button change=new Button(this);
  change.setText("Изменить состав");
  change.setAllCaps(false);
  fields.addView(change);
  TextView preview=text(fields,report.preview(),15,foreground,false);
  preview.setTextIsSelectable(true);
  ScrollView scroll=new ScrollView(this);
  scroll.addView(fields);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Предварительный просмотр")
    .setView(scroll).setNegativeButton("Отмена",null)
    .setPositiveButton("Поделиться",(d,w)->new AlertDialog.Builder(this).setTitle("Формат отчёта")
      .setItems(new String[]{"PDF","CSV"},(format,index)->shareReport(report,index==0))
      .setNegativeButton("Отмена",null).show()).create();
  change.setOnClickListener(v->{dialog.dismiss();chooseBuyerFields(chosen,carId);});
  dialog.setOnShowListener(ignored->{
   dialog.getButton(DialogInterface.BUTTON_POSITIVE).setAllCaps(false);
   dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setAllCaps(false);
  });
  dialog.show();
 }

 private void shareReport(VehicleReport.Scope scope, boolean pdf, boolean redact) {
  shareReport(new VehicleReport(car(),events,scope,redact),pdf);
 }

 private void shareReport(VehicleReport report,boolean pdf){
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

 void choosePdf(String carId,String eventId){
  pdfCarId=carId;pdfEventId=eventId;
  try{
   startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/pdf")
     .addCategory(Intent.CATEGORY_OPENABLE),PICK_PDF);
  }catch(ActivityNotFoundException error){
   pdfCarId=null;pdfEventId=null;
   Toast.makeText(this,"Системный выбор PDF недоступен",Toast.LENGTH_LONG).show();
  }
 }

 private void eventActions(int index, String title) {
  if(MileageRules.isReading(events.optJSONObject(index))){
   new AlertDialog.Builder(this).setTitle(title).setItems(new String[]{"Редактировать","Удалить"},(dialog,choice)->{
    if(choice==0)new MileageEditor(this).reading(index,null);
    else new AlertDialog.Builder(this).setTitle("Удалить показание пробега?")
      .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(confirm,which)->{
       if(persist(()->events.remove(index)))history();
      }).show();
   }).show();return;
  }
  new AlertDialog.Builder(this).setTitle(title).setItems(
    new String[]{"Редактировать", "Удалить", "Фото и PDF-вложения"}, (dialog, action) -> {
     if (action == 0) {
      event(index);
     } else if (action == 2) {
      JSONObject record = events.optJSONObject(index);
      if (record.has("id") || persist(() -> record.put("id", java.util.UUID.randomUUID().toString()))) {
       PdfAttachmentEditor.menu(this,record);
      }
     } else {
      new AlertDialog.Builder(this).setTitle("Удалить запись?")
        .setNegativeButton("Отмена", null)
        .setPositiveButton("Удалить", (confirm, which) -> {
         if (persist(() -> {
          JSONObject record=events.getJSONObject(index);
          PdfAttachments.removeForEvent(notebook,record.optString("car"),record.optString("id"));
          events.remove(index);
         })) history();
        }).show();
     }
    }).show();
 }
}
