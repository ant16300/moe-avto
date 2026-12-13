package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public final class VehiclePhotosTest {
 private Context context(){
  return androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
 }
 private byte[] imageBytes(JSONObject entry) throws Exception {
  try(java.io.InputStream in=context().getAssets().open(entry.getString("root")+"/"+entry.getString("file"));
      java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream()){
   byte[] buffer=new byte[8192];int count;
   while((count=in.read(buffer))!=-1)data.write(buffer,0,count);
   return data.toByteArray();
  }
 }
 @Test public void onlyReviewedGeneratedImagesAreBundled() throws Exception {
  Context c=context();
  assertEquals(0,c.getAssets().list("vehicle-photo-seed").length);
  assertEquals(0,c.getAssets().list("vehicle-photo-library").length);
  List<JSONObject> images=VehiclePhotos.load(c);
  byte[] manifest;
  try(java.io.InputStream in=c.getAssets().open("vehicle-render-library/index.json");
      java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
   byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
   manifest=out.toByteArray();
  }
  assertEquals(new JSONArray(new String(manifest,java.nio.charset.StandardCharsets.UTF_8)).length(),images.size());
  for(JSONObject entry:images){
   assertTrue(VehiclePhotos.approvedSource(entry));
   assertTrue(entry.getBoolean("reviewed"));
   assertTrue(VehiclePhotos.validVariant(entry));
   // Every packaged variant must resolve only within its documented identity.
   assertEquals("white",entry.getString("color"));
   int from=entry.getInt("yearFrom"),to=entry.getInt("yearTo");
   JSONObject car=new JSONObject().put("name",entry.getString("name"))
    .put("bodyType",entry.getString("bodyType")).put("year",Integer.toString(from));
   assertTrue(entry.getString("id"),VehiclePhotos.matchesVariant(entry,car));
   car.put("year",Integer.toString(to));
   assertTrue(entry.getString("id"),VehiclePhotos.matchesVariant(entry,car));
   car.put("year",Integer.toString(from-1));
   assertFalse(VehiclePhotos.matchesVariant(entry,car));
   car.put("year",Integer.toString(to+1));
   assertFalse(VehiclePhotos.matchesVariant(entry,car));
   car.put("year",Integer.toString(from)).put("bodyType","Несовместимый кузов");
   assertFalse(VehiclePhotos.matchesVariant(entry,car));
   car.put("bodyType",entry.getString("bodyType")).put("name","Unrelated test vehicle 999999");
   assertFalse(VehiclePhotos.matchesVariant(entry,car));
   byte[] data=imageBytes(entry);
   assertTrue(data.length<=360*1024);
   StringBuilder hash=new StringBuilder();
   for(byte b:java.security.MessageDigest.getInstance("SHA-256").digest(data))
    hash.append(String.format(Locale.ROOT,"%02x",b&255));
   assertEquals(entry.getString("sha256"),hash.toString());
   Bitmap decoded=BitmapFactory.decodeByteArray(data,0,data.length);
   assertNotNull(decoded);
   try{assertTrue(decoded.getWidth()<=1440&&decoded.getHeight()<=1440);}finally{decoded.recycle();}
   assertFalse(HeadlightPhoto.read(entry).isEmpty());
  }
 }
 @Test public void legacyCatalogImageIsRemovedWithoutTouchingUserPhotoOrMileage() throws Exception {
  JSONObject legacy=new JSONObject().put("id","car-a").put("km",15000)
   .put(PhotoSupport.KEY,"old-catalog-photo").put(VehiclePhotos.CREDIT,new JSONObject().put("id","commons"))
   .put(HeadlightPhoto.KEY,new JSONArray("[[0.1,0.2,0.3,0.4]]"));
  JSONObject personal=new JSONObject().put("id","car-b").put("km",20000)
   .put(PhotoSupport.KEY,"user-photo").put(HeadlightPhoto.KEY,new JSONArray("[[0.1,0.2,0.3,0.4]]"));
  JSONObject own=new JSONObject().put("id","car-c").put(PhotoSupport.KEY,"generated")
   .put(VehiclePhotos.CREDIT,new JSONObject().put("sourceType","generated").put("manualHeadlights",true));
  JSONArray cars=new JSONArray().put(legacy).put(personal).put(own);
  assertTrue(MainActivity.migrateCatalogHeadlights(context(),cars));
  assertFalse(legacy.has(PhotoSupport.KEY));assertFalse(legacy.has(VehiclePhotos.CREDIT));
  assertFalse(legacy.has(HeadlightPhoto.KEY));assertEquals(15000,legacy.getInt("km"));
  assertEquals("user-photo",personal.getString(PhotoSupport.KEY));
  assertEquals(20000,personal.getInt("km"));assertTrue(personal.has(HeadlightPhoto.KEY));
  assertEquals("generated",own.getString(PhotoSupport.KEY));
  assertFalse(MainActivity.migrateCatalogHeadlights(context(),cars));
 }
 @Test public void sourcePolicyRejectsUnverifiedOrAttributionRequiredImages() throws Exception {
  JSONObject cc0=new JSONObject().put("sourceType","cc0")
   .put("rightsVerified",true).put("rightsEvidence","Test fixture only")
   .put("sourceSha256",String.join("",Collections.nCopies(64,"a")))
   .put("sourceUrl","https://example.org/test")
   .put("licenseUrl","https://creativecommons.org/publicdomain/zero/1.0/");
  assertTrue(VehiclePhotos.approvedSource(cc0));
  assertFalse(VehiclePhotos.approvedSource(new JSONObject(cc0.toString()).put("rightsVerified",false)));
  assertFalse(VehiclePhotos.approvedSource(new JSONObject(cc0.toString()).put("sourceType","cc-by")));
  assertFalse(VehiclePhotos.approvedSource(new JSONObject(cc0.toString()).put("licenseUrl","https://creativecommons.org/licenses/by/4.0/")));
  assertFalse(VehiclePhotos.approvedSource(new JSONObject(cc0.toString()).put("sourceSha256","")));
  JSONObject pd=new JSONObject(cc0.toString()).put("sourceType","public-domain")
   .put("licenseUrl","https://creativecommons.org/publicdomain/mark/1.0/");
  assertTrue(VehiclePhotos.approvedSource(pd));
  JSONObject car=new JSONObject().put(PhotoSupport.KEY,"retained").put(VehiclePhotos.CREDIT,cc0);
  assertFalse(MainActivity.migrateCatalogHeadlights(context(),new JSONArray().put(car)));
  assertEquals("retained",car.getString(PhotoSupport.KEY));
 }
 @Test public void ccByAttributionIsRequiredAndAvailableOffline() throws Exception {
  JSONObject by=new JSONObject().put("sourceType","cc-by").put("rightsVerified",true)
   .put("rightsEvidence","Test only").put("sourceSha256",String.join("",Collections.nCopies(64,"a")))
   .put("sourceUrl","https://example.org/photo").put("licenseUrl","https://creativecommons.org/licenses/by/4.0/")
   .put("license","CC BY 4.0").put("author","Test photographer").put("title","Test photo")
   .put("changes","Удаление фона").put("attributionEvidence","Test only").put("thirdPartyRightsReviewed",true)
   .put("copyrightNotice","Copyright notice").put("priorChanges","Prior edits");
  assertTrue(VehiclePhotos.approvedSource(by));
  for(String key:Arrays.asList("author","title","changes","attributionEvidence","thirdPartyRightsReviewed")){
   JSONObject bad=new JSONObject(by.toString());bad.remove(key);assertFalse(VehiclePhotos.approvedSource(bad));
  }
  assertFalse(VehiclePhotos.approvedSource(new JSONObject(by.toString()).put("licenseUrl","https://creativecommons.org/licenses/by-nc/4.0/")));
  String details=VehiclePhotos.creditText(by);
  for(String expected:Arrays.asList("Test photographer","Test photo","CC BY 4.0","https://example.org/photo","Удаление фона","Copyright notice","Prior edits"))
   assertTrue(details.contains(expected));
  JSONObject saved=new JSONObject().put(PhotoSupport.KEY,"saved").put(VehiclePhotos.CREDIT,by);
  assertEquals(1,VehiclePhotos.sourceCredits(Arrays.asList(by),new JSONArray().put(saved)).size());
  assertEquals(1,VehiclePhotos.sourceCredits(Collections.emptyList(),new JSONArray().put(saved)).size());
  assertEquals(0,VehiclePhotos.sourceCredits(Collections.emptyList(),new JSONArray().put(new JSONObject().put(PhotoSupport.KEY,"personal"))).size());
 }
 @Test public void transparentPersonalPhotoSurvivesImportCropAndBackup() throws Exception {
  Context c=context();
  Bitmap original=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
  java.io.File file=java.io.File.createTempFile("personal-alpha-",".png",c.getCacheDir());
  Bitmap decoded=null,cropped=null,restored=null;
  try {
   original.eraseColor(android.graphics.Color.TRANSPARENT);
   android.graphics.Paint paint=new android.graphics.Paint();
   paint.setColor(0xffe6e9eb);
   new android.graphics.Canvas(original).drawRect(30,20,90,60,paint);
   try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){
    assertTrue(original.compress(Bitmap.CompressFormat.PNG,100,out));
   }
   String imported=PhotoSupport.copy(c.getContentResolver(),android.net.Uri.fromFile(file));
   JSONObject car=new JSONObject().put("id","alpha-test").put("name","Test vehicle").put("km",15000).put(PhotoSupport.KEY,imported);
   decoded=PhotoSupport.bitmap(car);
   assertNotNull(decoded);
   assertEquals(0,android.graphics.Color.alpha(decoded.getPixel(0,0)));
   assertEquals(255,android.graphics.Color.alpha(decoded.getPixel(60,40)));
   cropped=Bitmap.createBitmap(decoded,10,10,100,60);
   car.put(PhotoSupport.KEY,PhotoSupport.encodeArtwork(cropped));
   GarageStore.Snapshot snapshot=new GarageStore.Snapshot(new JSONArray().put(car),new JSONArray(),0,"dark");
   java.io.ByteArrayOutputStream archive=new java.io.ByteArrayOutputStream();
   BackupArchive.write(archive,snapshot,"alpha-test-password".toCharArray());
   GarageStore.Snapshot recovered=BackupArchive.read(new java.io.ByteArrayInputStream(archive.toByteArray()),"alpha-test-password".toCharArray());
   JSONObject saved=recovered.cars.getJSONObject(0);
   assertFalse(saved.has(VehiclePhotos.CREDIT));
   assertEquals(15000,saved.getInt("km"));
   assertEquals(car.getString(PhotoSupport.KEY),saved.getString(PhotoSupport.KEY));
   restored=PhotoSupport.bitmap(saved);
   assertNotNull(restored);
   assertEquals(100,restored.getWidth());assertEquals(60,restored.getHeight());
   assertEquals(0,android.graphics.Color.alpha(restored.getPixel(0,0)));
   assertEquals(255,android.graphics.Color.alpha(restored.getPixel(50,30)));
  }finally{
   if(restored!=null)restored.recycle();
   if(cropped!=null&&cropped!=decoded)cropped.recycle();
   if(decoded!=null)decoded.recycle();
   original.recycle();file.delete();
  }
 }
 @Test public void missingPhotoShowsLabeledIllustrationWithoutSavingFakePhoto() throws Exception {
  Context c=context();
  android.app.Instrumentation ins=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
  GarageStore.Snapshot previous;
  try(GarageStore store=new GarageStore(c)){
   previous=store.load();
   JSONObject car=new JSONObject().put("id","hybrid-fallback-test")
    .put("name","Uncatalogued test vehicle 999999").put("year","2020")
    .put("bodyType","Универсал").put("type","Легковой").put("km",15000);
   store.save(new GarageStore.Snapshot(new JSONArray().put(car),new JSONArray(),0,"dark"));
  }
  MainActivity activity=null;
  try{
   activity=(MainActivity)ins.startActivitySync(new android.content.Intent(c,MainActivity.class)
    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   ins.waitForIdleSync();
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Условная иллюстрация · не фото модели"))
    .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
   try(GarageStore store=new GarageStore(c)){
    JSONObject car=store.load().cars.getJSONObject(0);
    assertFalse(car.has(PhotoSupport.KEY));
    assertFalse(car.has(VehiclePhotos.CREDIT));
    assertFalse(car.has(HeadlightPhoto.KEY));
    assertEquals(15000,car.getInt("km"));
    assertEquals("Универсал",car.getString("bodyType"));
   }
  }finally{
   if(activity!=null){MainActivity closing=activity;ins.runOnMainSync(closing::finish);ins.waitForIdleSync();}
   try(GarageStore store=new GarageStore(c)){store.save(previous);}
  }
 }
 @Test public void onlyWhiteCatalogVariantsAreAccepted() throws Exception {
  JSONObject e=new JSONObject().put("yearFrom",2020).put("yearTo",2022).put("model","Test")
   .put("generation","I").put("phase","original").put("market","RU").put("bodyType","Седан");
  e.put("color","white");assertTrue(VehiclePhotos.validVariant(e));
  e.put("color","black");assertFalse(VehiclePhotos.validVariant(e));
  e.put("color","red");assertFalse(VehiclePhotos.validVariant(e));
 }
 @Test public void modelNumbersAreNotSubstringMatches() throws Exception {
  List<JSONObject> p=Arrays.asList(new JSONObject().put("name","Lada 2107").put("brand","Lada"),
   new JSONObject().put("name","Lada 21074").put("brand","Lada"));
  assertEquals(1,VehiclePhotos.matching(p,"ВАЗ-2107").size());
 }
 @Test public void russianAndLatinGenerationNamesMatch() throws Exception {
  List<JSONObject> p=Arrays.asList(new JSONObject().put("name","Lada Kalina 2 (VAZ-2192)").put("brand","Lada"),
   new JSONObject().put("name","Lada Kalina (VAZ-1119)").put("brand","Lada"),
   new JSONObject().put("name","Geely Monjaro").put("brand","Geely"));
  assertEquals(1,VehiclePhotos.matching(p,"Лада Калина II").size());
  assertEquals(1,VehiclePhotos.matching(p,"VAZ-2192").size());
  assertEquals(1,VehiclePhotos.matching(p,"Джили Монджаро").size());
  assertTrue(VehiclePhotos.matching(p,"Лада Калина 3").isEmpty());
 }
 @Test public void suggestionsSupportPrefixesAndTyposButNotDifferentModelNumbers(){
  List<String> names=Arrays.asList("Lada Kalina 2","Lada Vesta","Toyota Camry","Lada 2107","Lada 21074","Skoda Octavia","Volkswagen Golf","Nissan Qashqai");
  assertTrue(VehiclePhotos.suggestNames(names,"Лада Кал").contains("Lada Kalina 2"));
  assertTrue(VehiclePhotos.suggestNames(names,"Lada Kalna").contains("Lada Kalina 2"));
  assertTrue(VehiclePhotos.suggestNames(names,"тойота кам").contains("Toyota Camry"));
  assertTrue(VehiclePhotos.suggestNames(names,"Шко Ок").contains("Skoda Octavia"));
  assertTrue(VehiclePhotos.suggestNames(names,"Фольк Гол").contains("Volkswagen Golf"));
  assertTrue(VehiclePhotos.suggestNames(names,"Ниссан Каш").contains("Nissan Qashqai"));
  assertFalse(VehiclePhotos.suggestNames(names,"Lada 2108").contains("Lada 2107"));
 }
 @Test public void russianNamesAndNewModelAliasesMatch() throws Exception {
  List<String> names=Arrays.asList("Skoda Kodiaq","Nissan Almera","Mitsubishi Pajero","Kia Optima","Lada Niva Travel","Toyota Avensis");
  assertTrue(VehiclePhotos.suggestNames(names,"Шко Код").contains("Skoda Kodiaq"));
  assertTrue(VehiclePhotos.suggestNames(names,"Ниссан Альмера").contains("Nissan Almera"));
  assertTrue(VehiclePhotos.suggestNames(names,"Митсубиси Паджеро").contains("Mitsubishi Pajero"));
  assertTrue(VehiclePhotos.suggestNames(names,"Киа Оптима").contains("Kia Optima"));
  assertTrue(VehiclePhotos.suggestNames(names,"Лада Нива").contains("Lada Niva Travel"));
  assertFalse(VehiclePhotos.suggestNames(names,"Тойота Аурис").contains("Toyota Avensis"));
 }
 @Test public void searchRanksActualYearRangesAndModelAliases() throws Exception {
  JSONObject old=new JSONObject().put("name","Toyota Camry").put("yearFrom",1996).put("yearTo",2001);
  JSONObject current=new JSONObject().put("name","Toyota Camry").put("yearFrom",2006).put("yearTo",2011)
    .put("modelAliases",new JSONArray().put("Toyota XV40"));
  JSONObject legacy=new JSONObject().put("name","Toyota Camry").put("year","2005");
  List<JSONObject> entries=Arrays.asList(old,legacy,current);
  assertSame(current,VehiclePhotos.matching(entries,"Toyota Camry","2008").get(0));
  assertSame(old,VehiclePhotos.matching(entries,"Toyota Camry","1999").get(0));
  assertSame(legacy,VehiclePhotos.matching(entries,"Toyota Camry","2005").get(0));
  assertEquals(Collections.singletonList(current),VehiclePhotos.matching(entries,"Toyota XV40"));
 }
 @Test public void selectReviewedArtworkAndPersistHeadlights() throws Exception {
  Context c=context();
  List<JSONObject> entries=VehiclePhotos.load(c);
  // A debug build can be empty during artwork production. Release validation
  // separately rejects an empty catalog. Exercise actual resources when present.
  if(entries.isEmpty()){
   assertFalse("The dedicated artwork integration run requires a sample",
    "true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("requireArtworkFixture")));
   return;
  }
  if("true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("requireArtworkFixture"))){
   int expected=Integer.parseInt(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("expectedArtworkFixtures","1"));
   assertEquals(expected,entries.size());
   for(JSONObject fixture:entries){
    assertTrue(fixture.getBoolean("fixtureOnly"));
    JSONObject exact=new JSONObject().put("name",fixture.getString("name")).put("year",Integer.toString(fixture.getInt("yearFrom"))).put("bodyType",fixture.getString("bodyType"));
    assertTrue(VehiclePhotos.matchesVariant(fixture,exact));
    exact.put("year",Integer.toString(fixture.getInt("yearFrom")-1));
    assertFalse(VehiclePhotos.matchesVariant(fixture,exact));
   }
  }
  JSONObject entry=entries.get(0);
  android.app.Instrumentation ins=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
  GarageStore.Snapshot previous;
  try(GarageStore store=new GarageStore(c)){
   previous=store.load();
   String category=entry.getString("vehicleType");
   String type="motorcycle".equals(category)?"Мотоцикл":"trailer".equals(category)?"Прицеп":
       "commercial".equals(category)?"Грузовой":"Легковой";
   JSONObject car=new JSONObject().put("id","artwork-test").put("name",entry.getString("name"))
    .put("year",Integer.toString(entry.getInt("yearFrom"))).put("bodyType",entry.getString("bodyType"))
    .put("type",type).put("km",15000);
   store.save(new GarageStore.Snapshot(new JSONArray().put(car),new JSONArray(),0,"dark"));
  }
  MainActivity activity=null;
  try{
   activity=(MainActivity)ins.startActivitySync(new android.content.Intent(c,MainActivity.class)
    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   MainActivity current=activity;
   ins.runOnMainSync(()->VehiclePhotos.choose(current,current.car()));
   ins.waitForIdleSync();
   // The picker reloads JSON objects; identity/equality of separate JSONObject instances is not stable.
   androidx.test.espresso.Espresso.onData(new org.hamcrest.TypeSafeMatcher<JSONObject>(){
    public void describeTo(org.hamcrest.Description description){description.appendText("Artwork id "+entry.optString("id"));}
    @Override protected boolean matchesSafely(JSONObject candidate){return entry.optString("id").equals(candidate.optString("id"));}
   })
    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    .perform(androidx.test.espresso.action.ViewActions.click());
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Использовать фото"))
    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    .perform(androidx.test.espresso.action.ViewActions.click());
   try(GarageStore store=new GarageStore(c)){
    JSONObject saved=store.load().cars.getJSONObject(0);
    assertEquals("artwork-test",saved.getString("id"));assertEquals(15000,saved.getInt("km"));
    assertEquals(entry.getString("id"),saved.getJSONObject(VehiclePhotos.CREDIT).getString("id"));
    assertEquals(HeadlightPhoto.read(entry).size(),HeadlightPhoto.read(saved).size());
    Bitmap bitmap=PhotoSupport.bitmap(saved);assertNotNull(bitmap);bitmap.recycle();
   }
   if("true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("requireArtworkFixture"))){
    Set<String> colors=new HashSet<>();
    for(JSONObject fixture:entries){
     colors.add(fixture.getString("color"));
     JSONObject choice=new JSONObject(fixture.toString()).put("selectedColor",fixture.getString("color"));
     String data=android.util.Base64.encodeToString(imageBytes(fixture),android.util.Base64.NO_WRAP);
     ins.runOnMainSync(()->current.applyCatalogPhoto(current.car(),choice,data));ins.waitForIdleSync();
     try(GarageStore store=new GarageStore(c)){
      JSONObject actual=store.load().cars.getJSONObject(0);
      assertEquals(data,actual.getString(PhotoSupport.KEY));
      assertEquals(fixture.getString("color"),actual.getJSONObject(VehiclePhotos.CREDIT).getString("selectedColor"));
      assertEquals(HeadlightPhoto.encode(HeadlightPhoto.read(fixture)).toString(),actual.getJSONArray(HeadlightPhoto.KEY).toString());
      assertEquals(15000,actual.getInt("km"));
     }
    }
    assertEquals(new HashSet<>(Arrays.asList("white")),colors);
   }
   // Exercise independent source photo persistence and encrypted backup, not merely a
   // synthetic photo string. Keep the ordinary empty-library smoke test fast.
   JSONObject chosen=new JSONObject(entry.toString()).put("selectedColor",entry.getString("color"));
   String encoded=android.util.Base64.encodeToString(imageBytes(entry),android.util.Base64.NO_WRAP);
   ins.runOnMainSync(()->current.applyCatalogPhoto(current.car(),chosen,encoded));
   ins.waitForIdleSync();
   GarageStore.Snapshot snapshot;
   try(GarageStore store=new GarageStore(c)){snapshot=store.load();}
   JSONObject saved=snapshot.cars.getJSONObject(0);
   assertEquals(encoded,saved.getString(PhotoSupport.KEY));
   assertEquals(entry.getString("color"),saved.getJSONObject(VehiclePhotos.CREDIT).getString("selectedColor"));
   assertEquals(15000,saved.getInt("km"));
   assertEquals(HeadlightPhoto.encode(HeadlightPhoto.read(entry)).toString(),saved.getJSONArray(HeadlightPhoto.KEY).toString());
   java.io.ByteArrayOutputStream archive=new java.io.ByteArrayOutputStream();
   BackupArchive.write(archive,snapshot,"artwork-test-password".toCharArray());
   GarageStore.Snapshot restored=BackupArchive.read(new java.io.ByteArrayInputStream(archive.toByteArray()),"artwork-test-password".toCharArray());
   JSONObject recovered=restored.cars.getJSONObject(0);
   assertEquals(encoded,recovered.getString(PhotoSupport.KEY));
   assertEquals(saved.getJSONArray(HeadlightPhoto.KEY).toString(),recovered.getJSONArray(HeadlightPhoto.KEY).toString());
   assertEquals(15000,recovered.getInt("km"));
   assertFalse(MainActivity.migrateCatalogHeadlights(c,restored.cars));
  }finally{
   if(activity!=null){MainActivity closing=activity;ins.runOnMainSync(closing::finish);ins.waitForIdleSync();}
   try(GarageStore store=new GarageStore(c)){store.save(previous);}
  }
 }
}
