package ru.ant16300.moeavto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

final class FuelStatistics {
    static final String[] FUELS = {"Бензин", "Дизель", "Газ", "Электричество"};

    private FuelStatistics() {}

    static Map<String, Result> calculate(JSONArray events, String carId) {
        return summarize(cycles(events, carId), Integer.MAX_VALUE);
    }

    static Map<String, Result> recent(JSONArray events, String carId) {
        return summarize(cycles(events, carId), 3);
    }

    static Map<String, List<Cycle>> cycles(JSONArray events, String carId) {
        List<JSONObject> fills = new ArrayList<>();
        for (int i = 0; i < events.length(); i++) {
            JSONObject record = events.optJSONObject(i);
            if (record != null && carId.equals(record.optString("car"))
                    && "Заправка".equals(record.optString("type"))) fills.add(record);
        }
        // Dates are recorded at midnight; mileage orders entries on the same day.
        // Old imported records without dates cannot establish chronology: fall back to mileage.
        boolean dated = fills.stream().allMatch(record -> record.optLong("time",-1)>=0);
        Comparator<JSONObject> mileageOrder=Comparator.comparingLong(record -> record.optLong("km",-1));
        fills.sort(dated ? Comparator.comparingLong((JSONObject record)->record.optLong("time"))
                .thenComparing(mileageOrder) : mileageOrder.thenComparingLong(record->record.optLong("time")));
        Map<String, Meter> meters = new LinkedHashMap<>();
        Map<String, List<Cycle>> result = new LinkedHashMap<>();
        for (String fuel : FUELS) {
            meters.put(fuel, new Meter());
            result.put(fuel, new ArrayList<>());
        }
        long previousKm=-1;
        for (JSONObject record : fills) {
            long reading=record.optLong("km",-1);
            if(dated && reading>=0 && previousKm>reading) {
                // Odometer correction/replacement or inconsistent input: do not bridge the break.
                for(Meter affected:meters.values())affected.reset();
                for(List<Cycle> list:result.values())list.clear();
            }
            if(reading>=0)previousKm=reading;
            Meter meter = meters.get(record.optString("fuel"));
            BigDecimal quantity = decimal(record, "quantity");
            BigDecimal cost = decimal(record, "cost");
            long mileage = record.optLong("km",-1);
            if (meter == null || mileage < 0) {
                for (Meter affected : meters.values()) affected.reset();
            } else if (quantity == null || quantity.signum() <= 0 || cost == null
                    || cost.signum() < 0 || !(record.opt("full") instanceof Boolean)) {
                meter.reset();
            } else {
                Cycle cycle = meter.note(mileage, quantity, cost, record.optBoolean("full"),record.optLong("time"));
                if(cycle!=null) result.get(record.optString("fuel")).add(cycle);
            }
        }
        return result;
    }

    private static Map<String, Result> summarize(Map<String,List<Cycle>> cycles,int limit) {
        Map<String, Result> result = new LinkedHashMap<>();
        for(Map.Entry<String,List<Cycle>> e:cycles.entrySet()) {
            List<Cycle> list=e.getValue();
            int first=Math.max(0,list.size()-limit);
            if(first<list.size()) result.put(e.getKey(), aggregate(list,first,list.size()));
        }
        return result;
    }

    private static Result aggregate(List<Cycle> list,int from,int to) {
        BigDecimal distance=BigDecimal.ZERO,quantity=BigDecimal.ZERO,cost=BigDecimal.ZERO;
        for(int i=from;i<to;i++) {
            Cycle c=list.get(i);
            distance=distance.add(BigDecimal.valueOf(c.distance));
            quantity=quantity.add(c.quantity);
            cost=cost.add(c.cost);
        }
        return new Result(quantity.scaleByPowerOfTen(2).divide(distance,2,RoundingMode.HALF_UP),
                cost.divide(distance,2,RoundingMode.HALF_UP),to-from);
    }

    // Only compare two non-overlapping groups of three completed cycles.
    // 15% is an informational threshold, not a diagnosis of a fault.
    static Integer changePercent(List<Cycle> list) {
        if(list==null || list.size()<6) return null;
        int n=list.size();
        BigDecimal previous=aggregate(list,n-6,n-3).quantityPer100Km;
        BigDecimal recent=aggregate(list,n-3,n).quantityPer100Km;
        if(previous.signum()<=0)return null;
        return recent.subtract(previous).scaleByPowerOfTen(2)
                .divide(previous,0,RoundingMode.HALF_UP).intValue();
    }

    private static BigDecimal decimal(JSONObject record, String key) {
        try {
            return new BigDecimal(record.optString(key));
        } catch (NumberFormatException error) {
            return null;
        }
    }

    static final class Result {
        final BigDecimal quantityPer100Km;
        final BigDecimal costPerKm;
        final int count;

        Result(BigDecimal quantityPer100Km, BigDecimal costPerKm, int count) {
            this.quantityPer100Km = quantityPer100Km;
            this.costPerKm = costPerKm;
            this.count = count;
        }
    }

    static final class Cycle {
        final long distance,endKm,time;
        final BigDecimal quantity,cost;
        Cycle(long distance,long endKm,long time,BigDecimal quantity,BigDecimal cost) {
            this.distance=distance;this.endKm=endKm;this.time=time;this.quantity=quantity;this.cost=cost;
        }
        BigDecimal rate() {
            return quantity.scaleByPowerOfTen(2).divide(BigDecimal.valueOf(distance),2,RoundingMode.HALF_UP);
        }
    }

    private static final class Meter {
        long baseline = -1;
        BigDecimal pendingQuantity = BigDecimal.ZERO;
        BigDecimal pendingCost = BigDecimal.ZERO;

        Cycle note(long mileage, BigDecimal quantity, BigDecimal cost, boolean full,long time) {
            if (baseline >= 0) {
                pendingQuantity = pendingQuantity.add(quantity);
                pendingCost = pendingCost.add(cost);
            }
            if (!full) return null;
            Cycle cycle=null;
            if (baseline >= 0 && mileage > baseline) {
                cycle=new Cycle(mileage-baseline,mileage,time,pendingQuantity,pendingCost);
            }
            reset();
            baseline = mileage;
            return cycle;
        }

        void reset() {
            baseline = -1;
            pendingQuantity = BigDecimal.ZERO;
            pendingCost = BigDecimal.ZERO;
        }
    }
}
