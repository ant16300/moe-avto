package ru.ant16300.moeavto;
import android.content.Context;
import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public final class VehiclePhotosTest {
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
  assertTrue(coverage.getInt("photos")>=500);
  List<JSONObject> photos=VehiclePhotos.load(c);
  assertTrue(photos.size()>=coverage.getInt("photos"));
  org.json.JSONArray reviewed=coverage.getJSONArray("curatedMasks");
  assertTrue("Expected at least 208 reviewed library photos",reviewed.length()>=208);
  Map<String,JSONObject> byId=new HashMap<>();
  for(JSONObject entry:photos)byId.put(entry.optString("id"),entry);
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
  for(String name:Arrays.asList("Toyota Camry XV70","BMW 3 Series G20","Volkswagen Golf Mk7")){
   JSONObject entry=VehiclePhotos.matching(photos,name).get(0);
   try(java.io.InputStream in=c.getAssets().open(entry.optString("root")+"/"+entry.optString("file"))){
    android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeStream(in);
    assertNotNull(name,image);assertTrue(image.getWidth()<=1440);image.recycle();
   }
  }
 }
 @Test public void automaticPhotoNeverUsesAnotherModel() throws Exception {
  List<JSONObject> p=Arrays.asList(new JSONObject().put("name","Toyota Camry XV70").put("year","2017"),
    new JSONObject().put("name","Toyota Corolla E210").put("year","2018"));
  assertNull(VehiclePhotos.suggested(p,"Toyota","2019"));
  assertNull(VehiclePhotos.suggested(p,"Toyota RAV4","2019"));
  assertEquals("Toyota Camry XV70",VehiclePhotos.suggested(p,"Тойота Камри XV70","2019").optString("name"));
 }
 @Test public void makeOnlyDoesNotSelectAnArbitraryPhoto() throws Exception {
  List<JSONObject> p=Arrays.asList(
   new JSONObject().put("name","Land Rover Defender").put("brand","Land Rover"),
   new JSONObject().put("name","Alfa Romeo 75").put("brand","Alfa Romeo"));
  assertNull(VehiclePhotos.suggested(p,"Land Rover","2020"));
  assertNull(VehiclePhotos.suggested(p,"Alfa Romeo","1990"));
  assertEquals("Land Rover Defender",VehiclePhotos.suggested(p,"Land Rover Defender","2020").optString("name"));
 }
 @Test public void reviewedLightsNeverOverrideGeneration() throws Exception {
  JSONObject plain=new JSONObject().put("name","Volkswagen Golf Mk7").put("brand","Volkswagen").put("year","2012");
  JSONObject reviewed=new JSONObject(plain.toString()).put("headlightRegions",new org.json.JSONArray("[[0.1,0.2,0.3,0.4]]"));
  JSONObject newer=new JSONObject(reviewed.toString()).put("name","Volkswagen Golf Mk8").put("year","2019");
  assertSame(reviewed,VehiclePhotos.suggested(Arrays.asList(plain,reviewed,newer),"Volkswagen Golf Mk7","2017"));
  assertSame(newer,VehiclePhotos.suggested(Arrays.asList(plain,reviewed,newer),"Volkswagen Golf Mk8","2020"));
 }
 @Test public void latinAccentsAndRussianNamesAreEquivalent() throws Exception {
  List<JSONObject> p=Arrays.asList(
   new JSONObject().put("name","Citroën C3 Aircross").put("brand","Citroën"),
   new JSONObject().put("name","Fiat Doblò III").put("brand","Fiat"),
   new JSONObject().put("name","Škoda Octavia").put("brand","Škoda"),
   new JSONObject().put("name","Toyota Camry").put("brand","Toyota"));
  assertEquals(1,VehiclePhotos.matching(p,"Citroen C3 Aircross").size());
  assertEquals(1,VehiclePhotos.matching(p,"Ситроэн C3 Aircross").size());
  assertEquals(1,VehiclePhotos.matching(p,"Фиат Добло III").size());
  assertEquals(1,VehiclePhotos.matching(p,"Шкода Октавия").size());
  assertEquals(1,VehiclePhotos.matching(p,"Тойота Камри").size());
  assertTrue(VehiclePhotos.matching(p,"Fiat Doblo II").isEmpty());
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
