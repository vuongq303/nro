package nro.models.Bot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import nro.models.consts.ConstMap;

final class AiVillageRoster {

    private static final int[] VILLAGES = {ConstMap.LANG_ARU, ConstMap.LANG_MORI, ConstMap.LANG_KAKAROT};
    private static final int RACE_COUNT = 3;

    record Placement(int village, int zone, int slot) {}

    private record Seat(int accountId, int order) {}

    private AiVillageRoster() {}

    static Map<Integer, Placement> assign(Map<Integer, Integer> races, IntFunction<int[]> botSeatsByZone) {
        List<List<Integer>> racesInOrder = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        races.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
                racesInOrder.get(Math.floorMod(entry.getValue(), RACE_COUNT)).add(entry.getKey()));

        List<List<List<Integer>>> villages = new ArrayList<>(VILLAGES.length);
        for (int village = 0; village < VILLAGES.length; village++) {
            villages.add(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
        }
        int nextVillage = 0;
        for (int race = 0; race < RACE_COUNT; race++) {
            for (int accountId : racesInOrder.get(race)) {
                villages.get(nextVillage++ % VILLAGES.length).get(race).add(accountId);
            }
        }

        Map<Integer, Placement> placements = new HashMap<>();
        for (int village = 0; village < VILLAGES.length; village++) {
            int mapId = VILLAGES[village];
            List<List<Integer>> villageRaces = villages.get(village);
            int botCount = villageRaces.stream().mapToInt(List::size).sum();
            if (botCount == 0) {
                continue;
            }
            int[] zoneSizes = planZoneSizes(botCount, botSeatsByZone.apply(mapId));
            assignZones(placements, mapId, villageRaces, zoneSizes);
        }
        return placements;
    }

    private static int[] planZoneSizes(int botCount, int[] limits) {
        int[] sizes = new int[Math.max(1, limits.length)];
        int remaining = botCount;
        if (limits.length >= 2) {
            int pairs = Math.min(botCount / 2, Math.min(limits[0], limits[1]));
            sizes[0] = pairs;
            sizes[1] = pairs;
            remaining -= pairs * 2;
        }
        for (int zone = 0; zone < limits.length && remaining > 0; zone++) {
            int count = Math.min(remaining, limits[zone] - sizes[zone]);
            sizes[zone] += count;
            remaining -= count;
        }
        // Keep a placement for every bot even if all configured zones are full.
        sizes[sizes.length - 1] += remaining;
        return sizes;
    }

    private static void assignZones(Map<Integer, Placement> placements, int village,
            List<List<Integer>> races, int[] sizes) {
        List<List<Seat>> zoneRosters = new ArrayList<>(sizes.length);
        for (int size : sizes) {
            zoneRosters.add(new ArrayList<>(size));
        }
        List<Integer> racesBySize = List.of(0, 1, 2).stream()
                .sorted(Comparator.comparingInt(race -> races.get(race).size())).toList();
        for (int race : racesBySize) {
            // Place scarce races first so both primary zones can receive them.
            int[] raceCounts = new int[sizes.length];
            for (int accountId : races.get(race)) {
                int best = -1;
                for (int zone = 0; zone < sizes.length; zone++) {
                    int occupied = zoneRosters.get(zone).size();
                    if (occupied >= sizes[zone]) {
                        continue;
                    }
                    if (best == -1) {
                        best = zone;
                        continue;
                    }
                    int raceShare = raceCounts[zone] * sizes[best] - raceCounts[best] * sizes[zone];
                    boolean canBreakTie = zone < 2 || best >= 2 || raceCounts[zone] > 0;
                    if (raceShare < 0 || (raceShare == 0 && canBreakTie
                            && occupied * sizes[best] < zoneRosters.get(best).size() * sizes[zone])) {
                        best = zone;
                    }
                }
                int order = raceCounts[best]++ * RACE_COUNT + race;
                zoneRosters.get(best).add(new Seat(accountId, order));
            }
        }
        for (int zone = 0; zone < zoneRosters.size(); zone++) {
            List<Seat> seats = zoneRosters.get(zone);
            seats.sort(Comparator.comparingInt(Seat::order));
            for (int slot = 0; slot < seats.size(); slot++) {
                placements.put(seats.get(slot).accountId(), new Placement(village, zone, slot));
            }
        }
    }
}
