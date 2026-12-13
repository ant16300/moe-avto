package ru.ant16300.moeavto;
import android.graphics.RectF;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;
public final class HeadlightPhotoTest {
 @Test public void shadowOnlyForTransparentCutoutAndDoesNotMutateSource(){
  android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(120,80,android.graphics.Bitmap.Config.ARGB_8888);
  try{
   image.eraseColor(android.graphics.Color.WHITE);
   assertNull(HeadlightPhoto.transparentBounds(image));
   image.eraseColor(android.graphics.Color.TRANSPARENT);
   assertNull(HeadlightPhoto.transparentBounds(image));
   android.graphics.Paint paint=new android.graphics.Paint();
   paint.setColor(android.graphics.Color.WHITE);
   new android.graphics.Canvas(image).drawRect(24,16,96,64,paint);
   RectF bounds=HeadlightPhoto.transparentBounds(image);
   assertNotNull(bounds);
   assertEquals(.2f,bounds.left,.001f);
   assertEquals(.2f,bounds.top,.001f);
   assertEquals(.8f,bounds.right,.001f);
   assertEquals(.8f,bounds.bottom,.001f);
   assertEquals(android.graphics.Color.TRANSPARENT,image.getPixel(0,0));
   assertEquals(android.graphics.Color.WHITE,image.getPixel(60,40));
  }finally{image.recycle();}
 }
 @Test public void fullSizeCutoutBoundsPreserveGeometry(){
  android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(1440,960,android.graphics.Bitmap.Config.ARGB_8888);
  try{
   android.graphics.Paint paint=new android.graphics.Paint();
   paint.setColor(0xff87919a);
   new android.graphics.Canvas(image).drawRect(144,144,1296,792,paint);
   RectF bounds=HeadlightPhoto.transparentBounds(image);
   assertNotNull(bounds);
   assertEquals(.1f,bounds.left,.007f);
   assertEquals(.15f,bounds.top,.011f);
   assertEquals(.9f,bounds.right,.007f);
   assertEquals(.825f,bounds.bottom,.011f);
   assertEquals(0,image.getPixel(0,0));
   assertEquals(0xff87919a,image.getPixel(720,480));
  }finally{image.recycle();}
 }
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
 @Test public void glowChangesOnlyCalibratedHeadlightPixels(){
  android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(200,100,android.graphics.Bitmap.Config.ARGB_8888);
  final int background=0xff203040;
  RectF[] lamps={new RectF(20,35,60,48),new RectF(140,32,175,45)};
  android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
  try{
   for(float phase:new float[]{0f,.18f,.43f,.68f,.95f,1f}){
    image.eraseColor(background);
    android.graphics.Canvas canvas=new android.graphics.Canvas(image);
    float intensity=HeadlightPhoto.intensity(phase);
    for(RectF lamp:lamps)HeadlightPhoto.illuminate(canvas,lamp,paint,intensity);
    int[] changes=new int[lamps.length];
    for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
     if(image.getPixel(x,y)==background)continue;
     int lamp=-1;
     for(int i=0;i<lamps.length;i++)if(lamps[i].contains(x+.5f,y+.5f))lamp=i;
     assertTrue("Pixel outside calibrated optics changed",lamp>=0);
     changes[lamp]++;
    }
    for(int changed:changes){
     if(intensity>0)assertTrue("Each visible lamp must illuminate",changed>0);
     else assertEquals(0,changed);
    }
   }
  }finally{image.recycle();}
 }
 @Test public void calibratedWhitePhotoBothLampsFlashOnActualPhoto() throws Exception {
  android.content.Context context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
  if(!"true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("requireArtworkFixture")))return;
  java.util.List<JSONObject> entries=VehiclePhotos.load(context);
  assertEquals(Integer.parseInt(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("expectedArtworkFixtures","1")),entries.size());
  for(JSONObject entry:entries){
   byte[] bytes=VehiclePhotos.read(context,entry.getString("root")+"/"+entry.getString("file"),360*1024);
   android.graphics.Bitmap original=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);
   assertNotNull(original);
   int w=original.getWidth(),h=original.getHeight();
   java.util.List<RectF> lamps=new java.util.ArrayList<>();
   for(RectF r:HeadlightPhoto.read(entry))lamps.add(HeadlightPhoto.map(r,new RectF(0,0,w,h)));
   assertEquals(2,lamps.size());
   int[] baseline=new int[w*h],pixels=new int[w*h];
   original.getPixels(baseline,0,w,0,0,w,h);
   android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
   try{
    for(float phase:new float[]{0f,.18f,.43f,.68f,.95f,1f}){
     android.graphics.Bitmap frame=original.copy(android.graphics.Bitmap.Config.ARGB_8888,true);
     try{
      float glow=HeadlightPhoto.intensity(phase);
      android.graphics.Canvas canvas=new android.graphics.Canvas(frame);
      for(RectF lamp:lamps)HeadlightPhoto.illuminate(canvas,lamp,paint,glow);
      frame.getPixels(pixels,0,w,0,0,w,h);
      int[] changed=new int[2];
      for(int y=0;y<h;y++)for(int x=0;x<w;x++){
       int i=y*w+x;if(pixels[i]==baseline[i])continue;
       int match=-1;
       for(int k=0;k<2;k++){
        RectF r=lamps.get(k);
        if(x>=Math.floor(r.left)&&x<Math.ceil(r.right)&&y>=Math.floor(r.top)&&y<Math.ceil(r.bottom))match=k;
       }
       assertTrue("Unexpected pixel change outside calibrated lamp",match>=0);
       changed[match]++;
      }
      for(int n:changed)if(glow>0)assertTrue("Actual lamp must visibly change",n>0);else assertEquals(0,n);
     }finally{frame.recycle();}
    }
   }finally{original.recycle();}
  }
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
