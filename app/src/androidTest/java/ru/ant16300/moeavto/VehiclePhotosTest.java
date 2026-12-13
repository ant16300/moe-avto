package ru.ant16300.moeavto;
import android.content.Context;
import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public final class VehiclePhotosTest {
 @Test public void selectReviewedPhotoAndPersistItsHeadlights() throws Exception {
  android.app.Instrumentation ins=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
  Context context=ins.getTargetContext();
  GarageStore.Snapshot previous;
  try(GarageStore store=new GarageStore(context)){
   previous=store.load();
   org.json.JSONArray cars=new org.json.JSONArray();
   cars.put(new JSONObject().put("id","photo-test").put("name","Toyota Camry XV70")
    .put("year","2019").put("type","Легковой").put("km",15000));
   store.save(new GarageStore.Snapshot(cars,new org.json.JSONArray(),0,"dark"));
  }
  MainActivity activity=null;
  try {
   activity=(MainActivity)ins.startActivitySync(new android.content.Intent(context,MainActivity.class)
    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   MainActivity current=activity;
   ins.runOnMainSync(()->VehiclePhotos.choose(current,current.car()));
   ins.waitForIdleSync();
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withHint("Марка, модель, поколение"))
    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    .perform(androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
   androidx.test.espresso.Espresso.onData(org.hamcrest.Matchers.is((Object)"Toyota Camry (XV70) · фары готовы"))
    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    .perform(androidx.test.espresso.action.ViewActions.click());
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Проверить мигание фар"))
    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility(
       androidx.test.espresso.matcher.ViewMatchers.Visibility.VISIBLE)));
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Использовать фото"))
    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    .perform(androidx.test.espresso.action.ViewActions.click());
   try(GarageStore store=new GarageStore(context)){
    JSONObject car=store.load().cars.getJSONObject(0);
    assertEquals("photo-test",car.getString("id"));
    assertEquals(15000,car.getInt("km"));
    assertEquals("Q104541218",car.getJSONObject(VehiclePhotos.CREDIT).getString("id"));
    assertEquals(2,HeadlightPhoto.read(car).size());
    android.graphics.Bitmap saved=PhotoSupport.bitmap(car);
    assertNotNull(saved);saved.recycle();
   }
  } finally {
   if(activity!=null){MainActivity closing=activity;ins.runOnMainSync(closing::finish);ins.waitForIdleSync();}
   try(GarageStore store=new GarageStore(context)){store.save(previous);}
  }
 }
 @Test public void newGeometryOnlyMigratesToIdenticalUneditedCatalogPhoto() throws Exception {
  Context c=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
  JSONObject entry=VehiclePhotos.matching(VehiclePhotos.load(c),"Toyota Camry XV70").get(0);
  java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
  try(java.io.InputStream in=c.getAssets().open(entry.optString("root")+"/"+entry.optString("file"))){
   byte[] buffer=new byte[8192];int count;
   while((count=in.read(buffer))!=-1)data.write(buffer,0,count);
  }
  String photo=android.util.Base64.encodeToString(data.toByteArray(),android.util.Base64.NO_WRAP);
  JSONObject credit=new JSONObject(entry.toString());credit.remove(HeadlightPhoto.KEY);
  JSONObject base=new JSONObject().put(PhotoSupport.KEY,photo).put(VehiclePhotos.CREDIT,credit).put("km",15000);
  JSONObject eligible=new JSONObject(base.toString());
  JSONObject edited=new JSONObject(base.toString());edited.getJSONObject(VehiclePhotos.CREDIT).put("manualHeadlights",true);
  JSONObject different=new JSONObject(base.toString()).put(PhotoSupport.KEY,"different photo");
  JSONObject personal=new JSONObject().put(PhotoSupport.KEY,photo);
  JSONObject clearedLegacy=new JSONObject(base.toString()).put(VehiclePhotos.CREDIT,entry);
  org.json.JSONArray cars=new org.json.JSONArray().put(eligible).put(edited).put(different).put(personal).put(clearedLegacy);
  assertTrue(MainActivity.migrateCatalogHeadlights(c,cars));
  assertEquals(2,HeadlightPhoto.read(eligible).size());
  assertEquals(15000,eligible.getInt("km"));
  assertEquals(photo,eligible.getString(PhotoSupport.KEY));
  for(JSONObject unchanged:Arrays.asList(edited,different,personal,clearedLegacy))
   assertFalse(unchanged.has(HeadlightPhoto.KEY));
  assertFalse(MainActivity.migrateCatalogHeadlights(c,cars));
 }
 @Test public void bundledPhotosHaveModelAndCredit(){
  Context c=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
  List<JSONObject> photos=VehiclePhotos.load(c);
  assertTrue("Seed entries: "+photos.size(),photos.size()>=5);
  List<JSONObject> result=VehiclePhotos.matching(photos,"Toyota Camry XV70");
  assertFalse("Camry XV70 lookup",result.isEmpty());
  assertTrue(result.get(0).optString("name").contains("XV70"));
  assertFalse(result.get(0).optString("author").isEmpty());
  assertTrue(VehiclePhotos.matching(photos,"Toyota Camry nonexistent-generation").isEmpty());
  assertFalse("Cyrillic Camry lookup",VehiclePhotos.matching(photos,"Тойота Камри XV70").isEmpty());
 }
 @Test public void expandedLibraryMatchesManifestAndDecodes() throws Exception {
  Context c=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
  String[] files=c.getAssets().list("vehicle-photo-library");
  if(files==null || files.length==0)return; // offline source-only build has just the seed
  java.io.InputStream input=c.getAssets().open("vehicle-photo-library/coverage.json");
  java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
  try(java.io.InputStream in=input){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)data.write(b,0,n);}
  JSONObject coverage=new JSONObject(new String(data.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
  // Known emblem and rail/maritime entries are intentionally excluded.
  assertTrue("Photo coverage regressed",coverage.getInt("photos")>=2151);
  assertTrue("Make coverage regressed",coverage.getInt("brands")>=60);
  JSONObject types=coverage.getJSONObject("photosByType");
  int classified=0;
  for(Iterator<String> it=types.keys();it.hasNext();)classified+=types.getInt(it.next());
  assertEquals(coverage.getInt("photos"),classified);
  assertTrue(types.getInt("passenger")>0);
  assertTrue(types.getInt("motorcycle")>0);
  List<JSONObject> photos=VehiclePhotos.load(c);
  assertTrue(photos.size()>=coverage.getInt("photos"));
  org.json.JSONArray reviewed=coverage.getJSONArray("curatedMasks");
  assertTrue("Expected at least 139 reviewed library photos",reviewed.length()>=139);
  Map<String,JSONObject> byId=new HashMap<>();
  for(JSONObject entry:photos)byId.put(entry.optString("id"),entry);
  assertFalse("Non-vehicle Mercedes emblem must not be offered",byId.containsKey("Q461469"));
  JSONObject rejected=coverage.getJSONObject("rejectedPhotos");
  assertTrue(rejected.length()>=36);
  for(Iterator<String> it=rejected.keys();it.hasNext();){
   String id=it.next();assertFalse(id,byId.containsKey(id));
  }
  for(JSONObject entry:VehiclePhotos.forVehicleType(photos,"Легковой")){
   assertFalse("Motorcycle in car picker","motorcycle".equals(entry.optString("vehicleType")));
   assertFalse("Heavy commercial in car picker","commercial".equals(entry.optString("vehicleType")));
  }
  for(JSONObject entry:VehiclePhotos.forVehicleType(photos,"Мотоцикл"))
   assertEquals("motorcycle",entry.optString("vehicleType"));
  assertFalse(VehiclePhotos.forVehicleType(photos,"Мотоцикл").isEmpty());
  assertFalse(VehiclePhotos.forVehicleType(photos,"Грузовой").isEmpty());
  for(int i=0;i<reviewed.length();i++){
   String id=reviewed.getString(i);
   JSONObject entry=byId.get(id);
   assertNotNull(id,entry);
   assertFalse(id,HeadlightPhoto.read(entry).isEmpty());
   try(java.io.InputStream in=c.getAssets().open(entry.optString("root")+"/"+entry.optString("file"))){
    android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeStream(in);
    assertNotNull(id,image);image.recycle();
   }
  }
  for(String name:Arrays.asList("Лада Веста NG","Лада Гранта лифтбек","Хавал Джолион","Рено Дастер","Шкода Октавия","Чери Тигго 7","Лада Нива Тревел","Volkswagen Tiguan II","Volkswagen Tiguan III")){
   assertFalse(name,VehiclePhotos.matching(photos,name).isEmpty());
  }
  String[][] required={
   {"audi-a4-b8-sedan","Ауди А4 B8"},
   {"nissan-qashqai-j11-fl","Ниссан Кашкай J11"},
   {"mazda-cx5-kf","Мазда СХ-5"},
   {"skoda-rapid-russia-2017","Шкода Рапид"},
   {"renault-logan-ii-stepway","Рено Логан Степвей"},
   {"mitsubishi-outlander-iv","Митсубиси Аутлендер IV"}
  };
  for(String[] pair:required){
   JSONObject photo=byId.get(pair[0]);
   assertNotNull(pair[0],photo);
   assertFalse(pair[0],HeadlightPhoto.read(photo).isEmpty());
   assertTrue(pair[1],VehiclePhotos.matching(photos,pair[1]).stream()
       .anyMatch(item->pair[0].equals(item.optString("id"))));
  }
  assertFalse(VehiclePhotos.matching(photos,"Форд Фокус").isEmpty());
  assertFalse(VehiclePhotos.matching(photos,"Фольксваген Пассат B9").isEmpty());
  assertTrue(VehiclePhotos.matching(photos,"Ниссан Кашкай J99").isEmpty());
  assertTrue(VehiclePhotos.matching(photos,"Ауди А4 B99").isEmpty());
  for(String name:Arrays.asList("Toyota Camry XV70","BMW 3 Series G20","Volkswagen Golf Mk7")){
   JSONObject entry=VehiclePhotos.matching(photos,name).get(0);
   try(java.io.InputStream in=c.getAssets().open(entry.optString("root")+"/"+entry.optString("file"))){
    android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeStream(in);
    assertNotNull(name,image);assertTrue(image.getWidth()<=1440);image.recycle();
   }
  }
 }
 @Test public void modelNumbersAreNotSubstringMatches() throws Exception {
  List<JSONObject> p=Arrays.asList(new JSONObject().put("name","Lada 2107").put("brand","Lada"),
   new JSONObject().put("name","Lada 21074").put("brand","Lada"));
  assertEquals(1,VehiclePhotos.matching(p,"ВАЗ-2107").size());
 }
 @Test public void russianAndLatinGenerationNamesMatch() throws Exception {
  List<JSONObject> p=Arrays.asList(
   new JSONObject().put("name","Lada Kalina 2 (VAZ-2192)").put("brand","Lada"),
   new JSONObject().put("name","Lada Kalina (VAZ-1119)").put("brand","Lada"),
   new JSONObject().put("name","Geely Monjaro").put("brand","Geely"));
  assertEquals(1,VehiclePhotos.matching(p,"Лада Калина II").size());
  assertEquals(1,VehiclePhotos.matching(p,"VAZ-2192").size());
  assertEquals(1,VehiclePhotos.matching(p,"Джили Монджаро").size());
  assertTrue(VehiclePhotos.matching(p,"Лада Калина 3").isEmpty());
 }
 @Test public void yearRanksCandidatesButNeverProvesGeneration() throws Exception {
  List<JSONObject> p=Arrays.asList(
   new JSONObject().put("name","Volkswagen Golf Mk8").put("year","2019"),
   new JSONObject().put("name","Volkswagen Golf Mk7").put("year","2012"),
   new JSONObject().put("name","Volkswagen Golf Mk6").put("year","2008"));
  List<JSONObject> found=VehiclePhotos.matching(p,"Volkswagen Golf","2017");
  assertEquals(3,found.size());
  assertTrue(found.get(0).optString("name").contains("Mk7"));
  assertEquals(3,VehiclePhotos.matching(p,"Volkswagen Golf","").size());
  assertEquals(1,VehiclePhotos.matching(p,"Volkswagen Golf Mk8","2017").size());
 }
 @Test public void russianBrandAliasesAndReviewedMasks() throws Exception {
  List<JSONObject> p=Arrays.asList(
   new JSONObject().put("name","Volkswagen Golf Mk7"),
   new JSONObject().put("name","Volkswagen Golf Mk8"),
   new JSONObject().put("name","Hyundai Solaris"),
   new JSONObject().put("name","Mercedes-Benz C 200"));
  assertEquals(1,VehiclePhotos.matching(p,"Фольксваген Гольф Mk7").size());
  assertEquals(1,VehiclePhotos.matching(p,"Хёндай Солярис").size());
  assertEquals(1,VehiclePhotos.matching(p,"Мерседес Бенц C 200").size());
  Context c=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
  List<JSONObject> photos=VehiclePhotos.load(c);
  for(String id:Arrays.asList("Q104541218","Q56856213","Q55533476","Q62362","Q56403002")){
   JSONObject entry=null;
   for(JSONObject photo:photos)if(id.equals(photo.optString("id"))){entry=photo;break;}
   assertNotNull(id,entry);
   assertFalse(id,HeadlightPhoto.read(entry).isEmpty());
  }
 }
}
