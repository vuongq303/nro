package nro.models.managers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import nro.models.consts.ConstMap;
import nro.models.consts.ConstSuperRank;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.matches.dai_hoi_vo_thuat.SuperRank;
import nro.models.player.Player;
import nro.models.player_system.Template.WaitSuperRank;
import nro.models.server.Client;
import nro.models.server.Maintenance;
import nro.models.services.Service;
import nro.models.utils.Functions;
import nro.models.utils.Logger;

public class SuperRankManager implements Runnable {

    private static final SuperRankManager INSTANCE = new SuperRankManager();
    private static final int MAX_BOT_ARENAS = 8;

    private final List<WaitSuperRank> waitList = new ArrayList<>();
    private final Map<Zone, HumanArena> humanArenas = new HashMap<>();
    private final Set<Zone> botArenas = new HashSet<>();

    public enum Admission {
        STARTED, QUEUED, UNAVAILABLE
    }

    public static SuperRankManager gI() {
        return INSTANCE;
    }

    public static int firstBotArena(int zoneCount) {
        return Math.min(4, Math.max(1, zoneCount / 2));
    }

    @Override
    public void run() {
        while (!Maintenance.isRunning) {
            long startTime = System.currentTimeMillis();
            try {
                updateWaitingMatches();
            } catch (Exception e) {
                Logger.logException(SuperRankManager.class, e);
            }
            Functions.sleep(Math.max(500 - (System.currentTimeMillis() - startTime), 10));
        }
    }

    public synchronized boolean tryReserveBotArena(Zone zone) {
        if (!isRankArena(zone) || zone.getNumOfPlayers() > zone.maxPlayer - 2 || arenaOccupied(zone)) {
            return false;
        }
        int zoneCount = zone.map.zones.size();
        int start = firstBotArena(zoneCount);
        if (zone.zoneId < start || zone.zoneId >= Math.min(start + MAX_BOT_ARENAS, zoneCount)) {
            return false;
        }
        for (WaitSuperRank waiting : waitList) {
            Player player = Client.gI().getPlayer(waiting.playerId);
            if (player != null && player.zone == zone) {
                return false;
            }
        }
        return botArenas.add(zone);
    }

    public synchronized void releaseBotArena(Zone zone) {
        botArenas.remove(zone);
    }

    public Admission enter(Player player, long rivalId, boolean priority) {
        HumanArena arena;
        synchronized (this) {
            Zone current = player.zone;
            if (!isRankArena(current) || player.beforeDispose || currentlyCompeting(player.id)
                    || currentlyCompeting(rivalId) || awaitingCompetition(player.id) || awaitingCompetition(rivalId)) {
                return Admission.UNAVAILABLE;
            }
            Zone destination = priority ? nextHumanArena(current) : current;
            if (destination == null) {
                return Admission.UNAVAILABLE;
            }
            if (arenaOccupied(destination)) {
                waitList.add(new WaitSuperRank(player.id, rivalId));
                return Admission.QUEUED;
            }
            arena = reserveHumanArena(destination, player.id, rivalId);
        }
        return startHumanMatch(player, arena) ? Admission.STARTED : Admission.UNAVAILABLE;
    }

    private void updateWaitingMatches() {
        List<WaitSuperRank> pending;
        synchronized (this) {
            pending = List.copyOf(waitList);
        }
        for (WaitSuperRank waiting : pending) {
            Player player = Client.gI().getPlayer(waiting.playerId);
            HumanArena arena;
            synchronized (this) {
                Zone zone = player == null ? null : player.zone;
                if (!isRankArena(zone) || player.beforeDispose) {
                    waitList.remove(waiting);
                    continue;
                }
                if (arenaOccupied(zone) || !waitList.remove(waiting)) {
                    continue;
                }
                arena = reserveHumanArena(zone, waiting.playerId, waiting.rivalId);
            }
            if (!startHumanMatch(player, arena)) {
                Service.gI().sendThongBao(player, "Chưa thể vào võ đài lúc này. Vui lòng thử lại.");
            }
        }
    }

    private static boolean isRankArena(Zone zone) {
        return zone != null && zone.map != null && zone.map.mapId == ConstMap.DAI_HOI_VO_THUAT_113;
    }

    // Caller holds the monitor when finding or claiming a free arena.
    private boolean arenaOccupied(Zone zone) {
        return humanArenas.containsKey(zone) || botArenas.contains(zone);
    }

    private Zone nextHumanArena(Zone current) {
        for (Zone zone : current.map.zones) {
            if (!arenaOccupied(zone) && (zone == current || !zone.isFullPlayer())) {
                return zone;
            }
        }
        return null;
    }

    private HumanArena reserveHumanArena(Zone zone, long playerId, long rivalId) {
        HumanArena arena = new HumanArena(zone, playerId, rivalId);
        humanArenas.put(zone, arena);
        return arena;
    }

    private boolean startHumanMatch(Player player, HumanArena arena) {
        boolean started = false;
        try {
            var marker = player.idMark;
            if (marker == null) {
                return false;
            }
            synchronized (marker) {
                if (player.beforeDispose || !isRankArena(player.zone)) {
                    return false;
                }
                if (player.zone != arena.zone) {
                    ChangeMapService.gI().changeZone(player, arena.zone.zoneId);
                }
                if (player.zone != arena.zone) {
                    return false;
                }
                SuperRank match = new SuperRank(player, arena.rivalId, arena.zone);
                synchronized (this) {
                    arena.match = match;
                    started = match.isCompeting();
                }
            }
            return started;
        } finally {
            if (!started) {
                synchronized (this) {
                    humanArenas.remove(arena.zone, arena);
                }
            }
        }
    }

    public synchronized boolean canCompete(Player player) {
        return !currentlyCompeting(player.id) && !awaitingCompetition(player.id);
    }

    public synchronized boolean currentlyCompeting(long playerId) {
        return findHumanArena(playerId) != null;
    }

    public synchronized boolean awaitingCompetition(long playerId) {
        for (WaitSuperRank waiting : waitList) {
            if (waiting.playerId == playerId || waiting.rivalId == playerId) {
                return true;
            }
        }
        return false;
    }

    public synchronized boolean awaiting(Player player) {
        return ordinal(player.id) != -1;
    }

    public synchronized int ordinal(long id) {
        for (int i = 0; i < waitList.size(); i++) {
            if (waitList.get(i).playerId == id) {
                return i + 1;
            }
        }
        return -1;
    }

    public synchronized String getCompeting(long playerId) {
        HumanArena arena = findHumanArena(playerId);
        if (arena == null) {
            return "";
        }
        Player opponent = arena.match == null ? null
                : arena.playerId == playerId ? arena.match.getRival() : arena.match.getPlayer();
        return opponent == null ? ConstSuperRank.TEXT_DANG_THI_DAU
                : "VS " + opponent.name + " kv: " + arena.zone.zoneId;
    }

    private HumanArena findHumanArena(long playerId) {
        for (HumanArena arena : humanArenas.values()) {
            if (arena.playerId == playerId || arena.rivalId == playerId) {
                return arena;
            }
        }
        return null;
    }

    public synchronized void removeSPR(SuperRank match) {
        humanArenas.values().removeIf(arena -> arena.match == match);
    }

    private static final class HumanArena {
        private final Zone zone;
        private final long playerId;
        private final long rivalId;
        private SuperRank match;

        private HumanArena(Zone zone, long playerId, long rivalId) {
            this.zone = zone;
            this.playerId = playerId;
            this.rivalId = rivalId;
        }
    }
}
