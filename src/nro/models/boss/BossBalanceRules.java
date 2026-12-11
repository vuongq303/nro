package nro.models.boss;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import nro.models.boss.Broly.Broly;
import nro.models.boss.Broly.SuperBroly;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.map.Zone;
import nro.models.utils.Util;

public final class BossBalanceRules {
    public static final int BROLY_GROWTH_HP_CAP = 16_070_777;

    public record HpRoll(int min, int max) {}

    public record Profile(BossData firstForm, boolean natural, boolean skipFirstZones, boolean freePublicMap,
                          HpRoll nativeHpRoll) {
        public boolean allowsMap(nro.models.map.Map map) {
            return natural && BossManager.isAdminSpawnMapAllowed(map)
                    && map.zones.stream().anyMatch(this::allowsZone)
                    && (freePublicMap || Arrays.stream(firstForm.getMapJoin()).anyMatch(id -> id == map.mapId));
        }

        public boolean allowsZone(Zone zone) {
            if (requiresEmptyZone()) {
                return zone.zoneId >= 2;
            }
            return !skipFirstZones || zone.map.zones.size() <= 2 || zone.zoneId >= 2;
        }

        public boolean requiresEmptyZone() {
            return natural && nativeHpRoll != null;
        }

        public boolean canEditDamage() {
            return nativeHpRoll == null;
        }

        public int minHp() {
            return nativeHpRoll == null ? 1 : 100;
        }

        public int maxHp() {
            return nativeHpRoll == null ? Integer.MAX_VALUE : BROLY_GROWTH_HP_CAP;
        }
    }

    public record Override(Integer hp, Integer damage, Integer respawnSeconds, Integer spawnMapId,
                           Integer spawnZoneId, Integer spawnX, Integer spawnY) {
        public boolean empty() {
            return hp == null && damage == null && respawnSeconds == null && spawnMapId == null
                    && spawnZoneId == null && spawnX == null && spawnY == null;
        }
    }

    // These root actors use Boss.initBase, Boss.rest and Boss.joinMap for their first appearance.
    // Quest bosses stay on their authored maps. Other phases and owner-managed scripts stay native.
    private static final Map<Integer, Profile> PROFILES = Map.ofEntries(
            Map.entry(BossID.KUKU, natural(BossesData.KUKU, true)),
            Map.entry(BossID.MAP_DAU_DINH, natural(BossesData.MAP_DAU_DINH, true)),
            Map.entry(BossID.RAMBO, natural(BossesData.RAMBO, true)),
            Map.entry(BossID.TIEU_DOI_TRUONG, natural(BossesData.TIEU_DOI_TRUONG, true)),
            Map.entry(BossID.TIEU_DOI_TRUONG_NM, natural(BossesData.TIEU_DOI_TRUONG_NM, true)),
            Map.entry(BossID.FIDE, natural(BossesData.FIDE_DAI_CA_1, false)),
            Map.entry(BossID.COOLER, natural(BossesData.COOLER, false)),
            Map.entry(BossID.DR_KORE, natural(BossesData.DR_KORE, false)),
            Map.entry(BossID.ANDROID_14, natural(BossesData.ANDROID_14, false)),
            Map.entry(BossID.KING_KONG, natural(BossesData.KING_KONG, false)),
            Map.entry(BossID.XEN_BO_HUNG, natural(BossesData.XEN_BO_HUNG_1, false)),
            Map.entry(BossID.SIEU_BO_HUNG, natural(BossesData.SIEU_BO_HUNG_1, false)),
            Map.entry(BossID.BLACK_GOKU, natural(BossesData.BLACK_GOKU, true)),
            Map.entry(BossID.CUMBER, natural(BossesData.CUMBER, true)),
            Map.entry(BossID.BABY, natural(BossesData.BABY, false)),
            Map.entry(BossID.RONG_NHI, new Profile(BossesData.RONG_NHI, false, true, false, null)),
            Map.entry(BossID.BOJACK, natural(BossesData.BOJACK, true)),
            Map.entry(BossID.SUPER_BOJACK, new Profile(BossesData.SUPER_BOJACK_2, true, true, true, null)),
            Map.entry(BossID.BROLY, new Profile(Broly.adminTemplate(), true, true, false, new HpRoll(500, 100_000))),
            Map.entry(BossID.SUPER_BROLY, new Profile(SuperBroly.adminTemplate(), false, false, false,
                    new HpRoll(1_500_000, BROLY_GROWTH_HP_CAP))));

    private static final Map<Integer, Override> OVERRIDES = new ConcurrentHashMap<>();

    private BossBalanceRules() {}

    private static Profile natural(BossData data, boolean skipFirstZones) {
        return new Profile(data, true, skipFirstZones, false, null);
    }

    public static Profile profile(int bossId) {
        return PROFILES.get(bossId);
    }

    public static Override get(int bossId) {
        return OVERRIDES.get(bossId);
    }

    public static int rollBrolySpawnHp(int bossId) {
        Override value = get(bossId);
        HpRoll range = profile(bossId).nativeHpRoll();
        return value != null && value.hp() != null ? value.hp() : Util.nextInt(range.min(), range.max());
    }

    public static void publish(int bossId, Override value) {
        if (value == null || value.empty()) {
            OVERRIDES.remove(bossId);
        } else {
            OVERRIDES.put(bossId, value);
        }
    }
}
