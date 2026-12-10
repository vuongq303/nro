package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.EnumMap;
import java.util.Map;
import nro.models.player.NPoint;
import nro.models.player.Pet;

final class AdminDiscipleStats {

    private enum Stat {
        POWER("power", 1, 0),
        BASE_HP("baseHp", 5, 2),
        BASE_MP("baseMp", 6, 1),
        BASE_DAMAGE("baseDamage", 7, 1),
        BASE_DEFENSE("baseDefense", 8, 0),
        BASE_CRIT("baseCrit", 9, 0),
        HP("hp", 10, 1),
        MP("mp", 11, 0);

        final String key;
        final int index;
        final int min;

        Stat(String key, int index, int min) {
            this.key = key;
            this.index = index;
            this.min = min;
        }

        long max(int tier) {
            return switch (this) {
                case POWER -> NPoint.powerLimitAt(tier);
                case BASE_HP, BASE_MP -> NPoint.hpMpLimitAt(tier);
                case BASE_DAMAGE -> NPoint.damageLimitAt(tier);
                case BASE_DEFENSE -> NPoint.defenseLimitAt(tier);
                case BASE_CRIT -> NPoint.critLimitAt(tier);
                case HP, MP -> Integer.MAX_VALUE;
            };
        }

        long get(NPoint points) {
            return switch (this) {
                case POWER -> points.power;
                case BASE_HP -> points.hpg;
                case BASE_MP -> points.mpg;
                case BASE_DAMAGE -> points.dameg;
                case BASE_DEFENSE -> points.defg;
                case BASE_CRIT -> points.critg;
                case HP -> points.hp;
                case MP -> points.mp;
            };
        }

        void set(NPoint points, long value) {
            switch (this) {
                case POWER -> points.power = value;
                case BASE_HP -> points.hpg = (int) value;
                case BASE_MP -> points.mpg = (int) value;
                case BASE_DAMAGE -> points.dameg = (int) value;
                case BASE_DEFENSE -> points.defg = (int) value;
                case BASE_CRIT -> points.critg = (int) value;
                case HP -> points.setHp(value);
                case MP -> points.setMp(value);
            }
        }

        void validate(long value, int tier) {
            long max = max(tier);
            if (value < min || value > max) {
                throw new IllegalArgumentException(key + " phải từ " + min + " đến " + max + " ở giới hạn hiện tại.");
            }
        }
    }

    private static final Stat[] STATS = Stat.values();

    private AdminDiscipleStats() {
    }

    static JsonObject read(JsonArray encoded, Pet live) {
        JsonObject result = new JsonObject();
        if (encoded.size() == 0 && live == null) {
            result.add("tier", JsonNull.INSTANCE);
            result.add("stats", JsonNull.INSTANCE);
            result.add("limits", JsonNull.INSTANCE);
            return result;
        }
        JsonArray points = points(encoded);
        NPoint current = live == null ? null : live.nPoint;
        int tier = currentTier(points, live);
        JsonObject stats = new JsonObject();
        JsonObject limits = new JsonObject();
        for (Stat stat : STATS) {
            long value = current == null ? points.get(stat.index).getAsLong() : stat.get(current);
            if (stat == Stat.POWER) {
                stats.addProperty(stat.key, Long.toString(value));
                limits.addProperty(stat.key, Long.toString(stat.max(tier)));
            } else {
                stats.addProperty(stat.key, value);
                if (stat != Stat.HP && stat != Stat.MP) limits.addProperty(stat.key, stat.max(tier));
            }
        }
        stats.addProperty("potential", Long.toString(current == null ? points.get(2).getAsLong() : current.tiemNang));
        stats.addProperty("hpMax", current == null ? null : current.hpMax);
        stats.addProperty("mpMax", current == null ? null : current.mpMax);
        stats.addProperty("damage", current == null ? null : current.dame);
        stats.addProperty("defense", current == null ? null : current.def);
        stats.addProperty("crit", current == null ? null : current.crit);
        limits.addProperty("hp", current == null ? null : current.hpMax);
        limits.addProperty("mp", current == null ? null : current.mpMax);
        result.addProperty("tier", tier);
        result.add("stats", stats);
        result.add("limits", limits);
        return result;
    }

    static boolean requiresOfflineContext(JsonObject input) {
        return input.has(Stat.HP.key) || input.has(Stat.MP.key)
                || input.has(Stat.BASE_HP.key) || input.has(Stat.BASE_MP.key);
    }

    static Edit plan(JsonArray encoded, Pet live, Pet context, JsonObject input) {
        JsonArray points = points(encoded);
        int tier = currentTier(points, live);
        EnumMap<Stat, Long> changes = new EnumMap<>(Stat.class);
        for (Stat stat : STATS) {
            if (!input.has(stat.key)) continue;
            long value;
            try {
                value = Long.parseLong(AdminOperations.string(input, stat.key, 20).strip());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(stat.key + " phải là số nguyên.");
            }
            stat.validate(value, tier);
            changes.put(stat, value);
        }
        if (changes.size() != input.size() || changes.isEmpty()) {
            throw new IllegalArgumentException("Hãy chọn chỉ số đệ tử được hỗ trợ.");
        }
        if (requiresOfflineContext(input)) {
            capVitals(changes, live, context);
        }
        changes.forEach((stat, value) -> points.set(stat.index, new JsonPrimitive(value)));
        encoded.set(1, new JsonPrimitive(points.toString()));
        return new Edit(live, Map.copyOf(changes));
    }

    private static void capVitals(EnumMap<Stat, Long> changes, Pet live, Pet context) {
        if (context == null || context.nPoint == null) {
            throw new IllegalStateException("Không đọc được trang bị và hiệu ứng của đệ tử.");
        }
        NPoint current = context.nPoint;
        if (live != null && changes.containsKey(Stat.HP) && current.hp <= 0) {
            throw new IllegalArgumentException("Hãy hồi sinh đệ tử trước khi chỉnh HP.");
        }
        int baseHp = changes.getOrDefault(Stat.BASE_HP, (long) current.hpg).intValue();
        int baseMp = changes.getOrDefault(Stat.BASE_MP, (long) current.mpg).intValue();
        NPoint.VitalLimits max = current.previewPetVitals(baseHp, baseMp);
        capVital(changes, Stat.HP, Stat.BASE_HP, current.hp, max.hp());
        capVital(changes, Stat.MP, Stat.BASE_MP, current.mp, max.mp());
    }

    private static void capVital(EnumMap<Stat, Long> changes, Stat stat, Stat base, int current, int max) {
        if (changes.containsKey(stat) || changes.containsKey(base)) {
            if (max < 0 || (stat == Stat.HP && max == 0)) {
                throw new IllegalArgumentException("Giới hạn HP hoặc KI của đệ tử không hợp lệ.");
            }
            long value = changes.getOrDefault(stat, (long) current);
            changes.put(stat, Math.max(0L, Math.min(value, max)));
        }
    }

    static void validateLegacyPower(JsonArray encoded, Pet live, long power) {
        Stat.POWER.validate(power, currentTier(points(encoded), live));
    }

    private static int currentTier(JsonArray points, Pet live) {
        int tier;
        try {
            tier = live == null ? Integer.parseInt(points.get(0).getAsString()) : live.nPoint.limitPower;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Giới hạn sức mạnh của đệ tử không hợp lệ.");
        }
        if (tier < 0 || tier > NPoint.MAX_LIMIT) {
            throw new IllegalArgumentException("Giới hạn sức mạnh của đệ tử không hợp lệ.");
        }
        return tier;
    }

    private static JsonArray points(JsonArray encoded) {
        if (encoded.size() < 2) {
            throw new IllegalArgumentException("Nhân vật chưa có đệ tử.");
        }
        JsonElement stored = encoded.get(1);
        if (stored.isJsonPrimitive() && stored.getAsJsonPrimitive().isString()) {
            stored = new JsonParser().parse(stored.getAsString());
        }
        if (!stored.isJsonArray() || stored.getAsJsonArray().size() <= Stat.MP.index) {
            throw new IllegalArgumentException("Dữ liệu chỉ số đệ tử chưa đầy đủ.");
        }
        return stored.getAsJsonArray();
    }

    record Edit(Pet live, Map<Stat, Long> changes) {
        void apply() {
            if (live == null) return;
            for (Stat stat : STATS) {
                Long value = changes.get(stat);
                if (value != null) stat.set(live.nPoint, value);
            }
        }
    }
}
