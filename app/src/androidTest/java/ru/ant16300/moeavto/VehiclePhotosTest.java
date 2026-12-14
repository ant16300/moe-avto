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
 @Test public void noStockPhotosAreBundled() throws Exception {
  Context c=context();
  assertEquals(0,c.getAssets().list("vehicle-photo-seed").length);
  assertEquals(0,c.getAssets().list("vehicle-photo-library").length);
  for(String name:c.getAssets().list("vehicle-render-library"))
   assertEquals("index.json",name);
  // A legacy fixture belongs to the instrumentation APK, not the application.
  assertEquals(0,c.getAssets().list("legacy-photo").length);
  assertFalse(LegacyPhotoFixture.encoded().isEmpty());
 }
 @Test public void legacyCatalogImageIsRemovedWithoutTouchingUserPhotoOrMileage() throws Exception {
  JSONObject legacy=new JSONObject().put("id","car-a").put("km",15000)
   .put(PhotoSupport.KEY,"old-catalog-photo").put(VehiclePhotos.CREDIT,new JSONObject().put("id","commons"))
   .put("headlightRegions",new JSONArray("[[0.1,0.2,0.3,0.4]]"));
  JSONObject personal=new JSONObject().put("id","car-b").put("km",20000)
   .put(PhotoSupport.KEY,"user-photo").put("headlightRegions",new JSONArray("[[0.1,0.2,0.3,0.4]]"));
  JSONObject own=new JSONObject().put("id","car-c").put(PhotoSupport.KEY,"generated")
   .put(VehiclePhotos.CREDIT,new JSONObject().put("sourceType","generated").put("manualHeadlights",true));
  JSONArray cars=new JSONArray().put(legacy).put(personal).put(own);
  assertTrue(MainActivity.migrateLegacyPhotoPolicy(cars));
  assertFalse(legacy.has(PhotoSupport.KEY));assertFalse(legacy.has(VehiclePhotos.CREDIT));
  assertFalse(legacy.has("headlightRegions"));assertEquals(15000,legacy.getInt("km"));
  assertEquals("user-photo",personal.getString(PhotoSupport.KEY));
  assertEquals(20000,personal.getInt("km"));assertTrue(personal.has("headlightRegions"));
  assertEquals("generated",own.getString(PhotoSupport.KEY));
  assertFalse(MainActivity.migrateLegacyPhotoPolicy(cars));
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
  assertFalse(MainActivity.migrateLegacyPhotoPolicy(new JSONArray().put(car)));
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
   androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription("Иллюстрация автомобиля"))
    .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
   try(GarageStore store=new GarageStore(c)){
    JSONObject car=store.load().cars.getJSONObject(0);
    assertFalse(car.has(PhotoSupport.KEY));
    assertFalse(car.has(VehiclePhotos.CREDIT));
    assertFalse(car.has("headlightRegions"));
    assertEquals(15000,car.getInt("km"));
    assertEquals("Универсал",car.getString("bodyType"));
   }
  }finally{
   if(activity!=null){MainActivity closing=activity;ins.runOnMainSync(closing::finish);ins.waitForIdleSync();}
   try(GarageStore store=new GarageStore(c)){store.save(previous);}
  }
 }
 @Test public void legacyReviewedPhotoSurvivesWithoutStockPicker() throws Exception {
  Context c=context();
  JSONObject entry=LegacyPhotoFixture.credit();
  String encoded=LegacyPhotoFixture.encoded();
  JSONObject car=new JSONObject().put("id","artwork-test").put("name",entry.getString("name"))
   .put("year",Integer.toString(entry.getInt("yearFrom"))).put("bodyType",entry.getString("bodyType"))
   .put("type","Легковой").put("km",15000).put(PhotoSupport.KEY,encoded)
   .put(VehiclePhotos.CREDIT,new JSONObject(entry.toString()))
   .put("headlightRegions",entry.getJSONArray("headlightRegions"));
  GarageStore.Snapshot previous;
  try(GarageStore store=new GarageStore(c)){
   previous=store.load();
   store.save(new GarageStore.Snapshot(new JSONArray().put(car),new JSONArray(),0,"dark"));
  }
  android.app.Instrumentation ins=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
  MainActivity activity=null;
  try{
   activity=(MainActivity)ins.startActivitySync(new android.content.Intent(c,MainActivity.class)
    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   ins.waitForIdleSync();
   GarageStore.Snapshot snapshot;
   try(GarageStore store=new GarageStore(c)){snapshot=store.load();}
   JSONObject saved=snapshot.cars.getJSONObject(0);
   assertEquals(encoded,saved.getString(PhotoSupport.KEY));
   assertEquals(entry.getString("id"),saved.getJSONObject(VehiclePhotos.CREDIT).getString("id"));
   assertEquals(15000,saved.getInt("km"));
   assertEquals(car.getJSONArray("headlightRegions").toString(),saved.getJSONArray("headlightRegions").toString());
   Bitmap bitmap=PhotoSupport.bitmap(saved);assertNotNull(bitmap);bitmap.recycle();
   java.io.ByteArrayOutputStream archive=new java.io.ByteArrayOutputStream();
   BackupArchive.write(archive,snapshot,"artwork-test-password".toCharArray());
   GarageStore.Snapshot restored=BackupArchive.read(new java.io.ByteArrayInputStream(archive.toByteArray()),"artwork-test-password".toCharArray());
   JSONObject recovered=restored.cars.getJSONObject(0);
   assertEquals(encoded,recovered.getString(PhotoSupport.KEY));
   assertEquals(saved.getJSONArray("headlightRegions").toString(),recovered.getJSONArray("headlightRegions").toString());
   assertEquals(15000,recovered.getInt("km"));
   assertFalse(MainActivity.migrateLegacyPhotoPolicy(restored.cars));
  }finally{
   if(activity!=null){MainActivity closing=activity;ins.runOnMainSync(closing::finish);ins.waitForIdleSync();}
   try(GarageStore store=new GarageStore(c)){store.save(previous);}
  }
 }
}
