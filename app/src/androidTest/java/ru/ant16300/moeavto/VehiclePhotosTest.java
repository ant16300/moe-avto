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
  assertTrue(photos.size()>=5);
  List<JSONObject> result=VehiclePhotos.matching(photos,"Toyota Camry XV70");
  assertFalse(result.isEmpty());
  assertTrue(result.get(0).optString("name").contains("XV70"));
  assertFalse(result.get(0).optString("author").isEmpty());
  assertTrue(VehiclePhotos.matching(photos,"Toyota Camry nonexistent-generation").isEmpty());
  assertFalse(VehiclePhotos.matching(photos,"Тойота Камри XV70").isEmpty());
 }
 @Test public void modelNumbersAreNotSubstringMatches() throws Exception {
  List<JSONObject> p=Arrays.asList(new JSONObject().put("name","Lada 2107").put("brand","Lada"),
   new JSONObject().put("name","Lada 21074").put("brand","Lada"));
  assertEquals(1,VehiclePhotos.matching(p,"ВАЗ-2107").size());
 }
}
