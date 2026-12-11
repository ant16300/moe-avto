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
}
