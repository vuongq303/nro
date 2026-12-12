package nro.models.Bot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import nro.models.consts.ConstMap;

final class AiVillageRoster {

    private static final int[] VILLAGES = {ConstMap.LANG_ARU, ConstMap.LANG_MORI, ConstMap.LANG_KAKAROT};
    private static final int RACE_COUNT = 3;

    record Placement(int village, int slot) {}

    private record Seat(int accountId, int order) {}

    private AiVillageRoster() {}

    static Map<Integer, Placement> assign(Map<Integer, Integer> races) {
        List<List<Integer>> racesInOrder = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        races.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
                racesInOrder.get(Math.floorMod(entry.getValue(), RACE_COUNT)).add(entry.getKey()));

        List<List<Seat>> villages = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        int nextVillage = 0;
        for (int race = 0; race < RACE_COUNT; race++) {
            int[] fromRaceInVillage = new int[VILLAGES.length];
            for (int accountId : racesInOrder.get(race)) {
                int village = nextVillage++ % VILLAGES.length;
                // Interleave races within each village's zone and patrol groups as well.
                int order = fromRaceInVillage[village]++ * RACE_COUNT + race;
                villages.get(village).add(new Seat(accountId, order));
            }
        }

        Map<Integer, Placement> placements = new HashMap<>();
        for (int village = 0; village < VILLAGES.length; village++) {
            List<Seat> seats = villages.get(village);
            seats.sort(Comparator.comparingInt(Seat::order));
            for (int slot = 0; slot < seats.size(); slot++) {
                placements.put(seats.get(slot).accountId(), new Placement(VILLAGES[village], slot));
            }
        }
        return placements;
    }
}
