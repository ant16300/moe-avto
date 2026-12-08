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
        List<JSONObject> fills = new ArrayList<>();
        for (int i = 0; i < events.length(); i++) {
            JSONObject record = events.optJSONObject(i);
            if (record != null && carId.equals(record.optString("car"))
                    && "Заправка".equals(record.optString("type"))) {
                fills.add(record);
            }
        }
        fills.sort(Comparator.comparingLong((JSONObject record) -> record.optLong("km"))
                .thenComparingLong(record -> record.optLong("time")));
        Map<String, Meter> meters = new LinkedHashMap<>();
        for (String fuel : FUELS) {
            meters.put(fuel, new Meter());
        }
        for (JSONObject record : fills) {
            Meter meter = meters.get(record.optString("fuel"));
            BigDecimal quantity = decimal(record, "quantity");
            BigDecimal cost = decimal(record, "cost");
            if (meter == null) {
                for (Meter affected : meters.values()) affected.reset();
            } else if (quantity == null || quantity.signum() <= 0 || cost == null
                    || cost.signum() < 0 || !record.has("full")) {
                meter.reset();
            } else {
                meter.note(record.optLong("km"), quantity, cost, record.optBoolean("full"));
            }
        }
        Map<String, Result> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Meter> entry : meters.entrySet()) {
            Meter meter = entry.getValue();
            if (meter.distance.signum() != 0) {
                summaries.put(entry.getKey(), new Result(
                        meter.totalQuantity.scaleByPowerOfTen(2).divide(meter.distance, 2, RoundingMode.HALF_UP),
                        meter.totalCost.divide(meter.distance, 2, RoundingMode.HALF_UP)));
            }
        }
        return summaries;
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

        Result(BigDecimal quantityPer100Km, BigDecimal costPerKm) {
            this.quantityPer100Km = quantityPer100Km;
            this.costPerKm = costPerKm;
        }
    }

    private static final class Meter {
        long baseline = -1;
        BigDecimal pendingQuantity = BigDecimal.ZERO;
        BigDecimal pendingCost = BigDecimal.ZERO;
        BigDecimal distance = BigDecimal.ZERO;
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;

        void note(long mileage, BigDecimal quantity, BigDecimal cost, boolean full) {
            if (baseline >= 0) {
                pendingQuantity = pendingQuantity.add(quantity);
                pendingCost = pendingCost.add(cost);
            }
            if (!full) return;
            if (baseline >= 0 && mileage == baseline) return;
            if (baseline >= 0 && mileage > baseline) {
                distance = distance.add(BigDecimal.valueOf(mileage - baseline));
                totalQuantity = totalQuantity.add(pendingQuantity);
                totalCost = totalCost.add(pendingCost);
            }
            reset();
            baseline = mileage;
        }

        void reset() {
            baseline = -1;
            pendingQuantity = BigDecimal.ZERO;
            pendingCost = BigDecimal.ZERO;
        }
    }
}
