package ru.ant16300.moeavto;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class VehicleCatalogTest {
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
