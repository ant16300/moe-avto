package ru.ant16300.moeavto;
import android.graphics.RectF;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;
public final class HeadlightPhotoTest {
 @Test public void regionsRoundTrip() throws Exception {
  JSONObject car=new JSONObject();
  car.put(HeadlightPhoto.KEY,HeadlightPhoto.encode(Arrays.asList(
    new RectF(.1f,.3f,.25f,.4f),new RectF(.7f,.3f,.9f,.4f))));
  assertEquals(2,HeadlightPhoto.read(new JSONObject(car.toString())).size());
  assertEquals(.7f,HeadlightPhoto.read(car).get(1).left,.0001f);
  car.remove(HeadlightPhoto.KEY);
  assertTrue(HeadlightPhoto.read(car).isEmpty());
 }
 @Test public void invalidRegionsIgnored() throws Exception {
  JSONObject car=new JSONObject("{\"headlightRegions\":[[0,0,2,1],[0.2,0.2,0.2,0.5],[0.1,0.2,0.3,0.4],[\"bad\",0,1,1]]}");
  assertEquals(1,HeadlightPhoto.read(car).size());
 }
 @Test public void mapping() {
  RectF image=HeadlightPhoto.fit(300,100,100,100);
  RectF r=HeadlightPhoto.map(new RectF(.1f,.2f,.3f,.4f),image);
  assertEquals(110f,r.left,.01f);assertEquals(20f,r.top,.01f);assertEquals(130f,r.right,.01f);
 }
 @Test public void exactlyTwoPulses(){
  int peaks=0;boolean above=false;
  for(int i=0;i<=100;i++){
   float v=HeadlightPhoto.intensity(i/100f);
   assertTrue(v>=0&&v<=1.00001f);
   if(v>.8f&&!above)peaks++;
   above=v>.8f;
  }
  assertEquals(2,peaks);assertEquals(0f,HeadlightPhoto.intensity(0),0f);assertEquals(0f,HeadlightPhoto.intensity(1),0f);
 }
 @Test public void renderedPhotoLightsOnlyAtTwoPeaks(){
  android.app.Instrumentation ins=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
  ins.runOnMainSync(()->{
   android.graphics.Bitmap source=android.graphics.Bitmap.createBitmap(200,100,android.graphics.Bitmap.Config.ARGB_8888);
   source.eraseColor(0xff303030);
   android.graphics.Bitmap out=android.graphics.Bitmap.createBitmap(300,100,android.graphics.Bitmap.Config.ARGB_8888);
   try {
    HeadlightPhoto view=new HeadlightPhoto(ins.getTargetContext(),source,Arrays.asList(
     new RectF(.15f,.4f,.25f,.6f),new RectF(.75f,.4f,.85f,.6f)),false);
    view.layout(0,0,300,100);
    for(float phase:new float[]{0f,.17f,.43f,.67f,1f}){
     out.eraseColor(0xff000000);
     float intensity=HeadlightPhoto.intensity(phase);
     view.drawFrame(new android.graphics.Canvas(out),intensity);
     if(intensity>.9f){
      assertTrue(android.graphics.Color.red(out.getPixel(90,50))>100);
      assertTrue(android.graphics.Color.red(out.getPixel(210,50))>100);
     }else{
      assertEquals(0xff303030,out.getPixel(90,50));
      assertEquals(0xff303030,out.getPixel(210,50));
     }
     assertEquals("Center body must not flash",0xff303030,out.getPixel(150,50));
     assertEquals("Light must remain inside image",0xff000000,out.getPixel(10,50));
    }
   }finally{source.recycle();out.recycle();}
  });
 }
 @Test public void actualOfflineCatalogLoads(){
  android.content.Context context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
  java.util.SortedMap<String,java.util.List<String>> catalog=VehicleCatalog.load(context);
  assertTrue(catalog.size()>950);
  assertTrue(VehicleCatalog.entries(context).length>16000);
  assertTrue(catalog.get("Lada").contains("Kalina 2"));
  assertTrue(catalog.get("Geely").contains("Monjaro"));
  assertTrue(catalog.get("Toyota").contains("Camry"));
 }
 @Test public void catalogContainsInternationalAndLocalMakes(){
  java.util.List<String> brands=Arrays.asList(VehicleCatalog.brands());
  assertTrue(brands.size()>150);
  for(String brand:Arrays.asList("Lada","ВАЗ","Geely","Toyota","BMW","Haval","УАЗ"))assertTrue(brands.contains(brand));
 }
 @Test public void silhouetteFamiliesAndFallbacks(){
  assertEquals(15,GarageArtwork.profile("Лада Калина 2",2014,"Легковой"));
  assertEquals(16,GarageArtwork.profile("Geely Monjaro",2023,"Легковой"));
  assertEquals(9,GarageArtwork.profile("Фольксваген Гольф",2017,"Легковой"));
  assertEquals(10,GarageArtwork.profile("Toyota RAV4",2020,"Легковой"));
  assertEquals(11,GarageArtwork.profile("Toyota Land Cruiser",2021,"Легковой"));
  assertEquals(12,GarageArtwork.profile("Toyota Hilux",2021,"Легковой"));
  assertEquals(13,GarageArtwork.profile("Toyota Alphard",2020,"Легковой"));
  assertEquals(14,GarageArtwork.profile("Ford Mustang",2020,"Легковой"));
  assertEquals(17,GarageArtwork.profile("Skoda Octavia",2021,"Легковой"));
  assertEquals(18,GarageArtwork.profile("Ford Transit",2020,"Легковой"));
  assertEquals(0,GarageArtwork.profile("Unknown custom model",0,"Легковой"));
  assertEquals(6,GarageArtwork.profile("Unknown custom model",0,"Грузовой"));
  assertEquals(7,GarageArtwork.profile("Unknown custom model",0,"Мотоцикл"));
  assertEquals(8,GarageArtwork.profile("Unknown custom model",0,"Прицеп"));
 }
 @Test public void manualBodyIsOptionalAndStable(){
  assertEquals(12,GarageArtwork.resolvedProfile("Unknown custom model",0,"Легковой","pickup"));
  assertEquals(15,GarageArtwork.resolvedProfile("Лада Калина 2",2014,"Легковой",""));
  assertEquals(16,GarageArtwork.resolvedProfile("Geely Monjaro",2023,"Легковой","invalid"));
  assertEquals(6,GarageArtwork.resolvedProfile("Truck",2020,"Грузовой","sedan"));
  assertEquals(8,GarageArtwork.resolvedProfile("Trailer",2020,"Прицеп","suv"));
  for(int j=0;j<GarageArtwork.BODY_NAMES.length;j++)
    assertEquals(j,GarageArtwork.bodyPosition(GarageArtwork.bodyId(j)));
 }
 @Test public void frontMotifsDistinguishGenerationsAndFamilies(){
  assertNotEquals(GarageArtwork.frontStyle("Toyota Camry XV50",2015),GarageArtwork.frontStyle("Toyota Camry XV70",2019));
  assertNotEquals(GarageArtwork.frontStyle("Toyota Camry XV70",2019),GarageArtwork.frontStyle("Toyota Camry XV80",2024));
  assertNotEquals(GarageArtwork.frontStyle("Lada Vesta",2018),GarageArtwork.frontStyle("Lada Vesta NG",2023));
  assertNotEquals(GarageArtwork.frontStyle("BMW 3 Series",2020),GarageArtwork.frontStyle("Audi A4",2020));
  assertNotEquals(GarageArtwork.frontStyle("ВАЗ 2106",1999),GarageArtwork.frontStyle("ВАЗ 2107",2010));
 }
}
