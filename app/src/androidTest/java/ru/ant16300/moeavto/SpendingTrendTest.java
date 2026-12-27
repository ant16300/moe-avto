package ru.ant16300.moeavto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SpendingTrendTest {
    private static final ZoneId ZONE=ZoneId.of("Europe/Samara");
    private JSONObject expense(String car,int year,int month,int day,double cost) throws Exception {
        return new JSONObject().put("car",car).put("time",
                ZonedDateTime.of(year,month,day,12,0,0,0,ZONE).toInstant().toEpochMilli()).put("cost",cost);
    }

    @Test public void spansSixMonthsEndingAtSelectedMonthAndOnlySelectedCar() throws Exception {
        JSONArray values=new JSONArray().put(expense("a",2026,6,30,999))
                .put(expense("a",2026,7,1,13.50)).put(expense("a",2026,12,31,20))
                .put(expense("a",2026,12,15,2.25)).put(expense("b",2026,12,31,500))
                .put(expense("a",2027,1,1,1000));
        BigDecimal[] result=SpendingScreen.trend(values,"a",false,YearMonth.of(2026,12),ZONE);
        assertEquals(6,result.length);
        assertEquals(0,new BigDecimal("13.5").compareTo(result[0]));
        assertEquals(0,BigDecimal.ZERO.compareTo(result[1]));
        assertEquals(0,new BigDecimal("22.25").compareTo(result[5]));
    }

    @Test public void yearlyTrendIncludesAllMonthsOfEachSelectedYear() throws Exception {
        JSONArray values=new JSONArray().put(expense("a",2021,1,1,1))
                .put(expense("a",2021,12,31,2)).put(expense("a",2026,12,31,10))
                .put(expense("a",2020,12,31,50)).put(expense("a",2027,1,1,100));
        BigDecimal[] result=SpendingScreen.trend(values,"a",true,YearMonth.of(2026,5),ZONE);
        assertEquals(0,new BigDecimal("3").compareTo(result[0]));
        assertEquals(0,new BigDecimal("10").compareTo(result[5]));
        assertEquals(0,BigDecimal.ZERO.compareTo(result[4]));
    }
}
