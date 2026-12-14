package nro.models.Bot;

import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import nro.models.consts.ConstMap;
import nro.models.database.AiTournamentRankDAO;
import nro.models.managers.SuperRankManager;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.player.Player;
import nro.models.services.PlayerService;
import nro.models.services.Service;
import nro.models.utils.Logger;

/** Queues account-backed bots for live matches in the Siêu Hạng venue. */
final class AiTournament {

    private static final int ARENA_MAP = ConstMap.DAI_HOI_VO_THUAT_113;
    private static final int LOBBY_MAP = ConstMap.DAI_HOI_VO_THUAT;
    private static final int MAX_ARENAS = 8;
    private static final int UPDATE_MS = 350;
    private static final int REST_MS = 4_000;
    private static final int MAP_RETRY_MS = 2_000;
    private static final int DATABASE_RETRY_MS = 15_000;

    private final Map<Player, Entrant> entrants = new LinkedHashMap<>();
    private final List<Bout> bouts = new ArrayList<>();
    private final Deque<Settlement> results = new ArrayDeque<>();
    private boolean schemaReady;
    private long nextUpdate;
    private long nextDatabaseAttempt;

    void enroll(Player player, AiCombat combat, long now) {
        entrants.put(player, new Entrant(player, combat, now));
    }

    void withdraw(Player player, long now) {
        Entrant entrant = entrants.remove(player);
        if (entrant != null && entrant.bout != null) {
            Bout bout = entrant.bout;
            bout.match.cancel();
            bouts.remove(bout);
            finish(bout, now);
        }
    }

    void play(Player player, long now) {
        Entrant entrant = entrants.get(player);
        if (entrant.bout != null) {
            AiTournamentMatch match = entrant.bout.match;
            if (match.isActive() && !entrant.combat.advancePvpCast(now)) {
                Player opponent = match.opponentOf(player);
                if (opponent != null) {
                    entrant.combat.attack(opponent);
                }
            }
            return;
        }
        if (player.pvp != null) {
            return;
        }
        if (!isWaitingZone(player.zone) && now >= entrant.nextTransferAt) {
            entrant.nextTransferAt = now + MAP_RETRY_MS;
            transferToWaitingZone(entrant);
        }
        if (isWaitingZone(player.zone) && player.isDie()) {
            restoreVitals(player);
        }
        if (!entrant.registered && schemaReady && now >= nextDatabaseAttempt) {
            try {
                AiTournamentRankDAO.register(player);
                entrant.registered = true;
            } catch (SQLException e) {
                databaseUnavailable(now, e);
            }
        }
    }

    void update(long now) {
        if (now < nextUpdate) {
            return;
        }
        nextUpdate = now + UPDATE_MS;
        for (var iterator = bouts.iterator(); iterator.hasNext();) {
            Bout bout = iterator.next();
            bout.match.advance(now);
            if (bout.match.outcome() != null) {
                iterator.remove();
                finish(bout, now);
            }
        }
        if (entrants.isEmpty() && results.isEmpty()) {
            return;
        }
        if (!saveResults(now)) {
            return;
        }
        startNextBout(now);
    }

    void close(long now) {
        for (Bout bout : bouts) {
            bout.match.cancel();
            finish(bout, now);
        }
        bouts.clear();
        entrants.clear();
        if (!results.isEmpty()) {
            nextDatabaseAttempt = 0;
            saveResults(now);
        }
    }

    private boolean saveResults(long now) {
        if (now < nextDatabaseAttempt) {
            return false;
        }
        try {
            if (!schemaReady) {
                AiTournamentRankDAO.ensureSchema();
                schemaReady = true;
            }
            while (!results.isEmpty()) {
                Settlement result = results.peekFirst();
                AiTournamentRankDAO.recordMatch(result.id, result.firstId, result.secondId, result.result);
                results.removeFirst();
            }
            return true;
        } catch (SQLException e) {
            databaseUnavailable(now, e);
            return false;
        }
    }

    private void databaseUnavailable(long now, SQLException error) {
        nextDatabaseAttempt = now + DATABASE_RETRY_MS;
        Logger.logException(AiTournament.class, error, "Không thể cập nhật Top 100 Bot");
    }

    private void startNextBout(long now) {
        if (bouts.size() >= MAX_ARENAS) {
            return;
        }
        List<Entrant> waiting = entrants.values().stream()
                .filter(entrant -> entrant.registered && entrant.bout == null && entrant.readyAt <= now
                        && canUsePlayer(entrant.player) && entrant.player.pvp == null && !entrant.player.isDie()
                        && isWaitingZone(entrant.player.zone))
                .sorted(Comparator.comparingLong(entrant -> entrant.readyAt))
                .toList();
        if (waiting.size() < 2) {
            return;
        }
        Entrant first = waiting.get(0);
        Entrant second = waiting.stream().skip(1).filter(entrant -> entrant.player.id != first.previousOpponent)
                .findFirst().orElse(waiting.get(1));
        Zone arena = reserveArena();
        if (arena == null) {
            return;
        }
        boolean transferred = false;
        try {
            moveToArena(first, arena, 334);
            moveToArena(second, arena, 434);
            if (first.player.zone != arena || second.player.zone != arena) {
                return;
            }
            restoreVitals(first.player);
            restoreVitals(second.player);
            AiTournamentMatch match = new AiTournamentMatch(first.player, second.player, now);
            Bout bout = new Bout(UUID.randomUUID(), arena, match, first, second);
            first.bout = bout;
            second.bout = bout;
            bouts.add(bout);
            transferred = true;
        } finally {
            if (!transferred) {
                SuperRankManager.gI().releaseBotArena(arena);
                first.readyAt = second.readyAt = now + MAP_RETRY_MS;
            }
        }
    }

    private void finish(Bout bout, long now) {
        AiTournamentMatch.Outcome outcome = bout.match.outcome();
        if (outcome != null && outcome.reason() != AiTournamentMatch.ResultReason.CANCELLED
                && outcome.reason() != AiTournamentMatch.ResultReason.FORFEIT) {
            AiTournamentRankDAO.Result result = outcome.winner() == bout.first.player ? AiTournamentRankDAO.Result.FIRST_WIN
                    : outcome.winner() == bout.second.player ? AiTournamentRankDAO.Result.SECOND_WIN
                    : AiTournamentRankDAO.Result.DRAW;
            results.addLast(new Settlement(bout.id, bout.first.id, bout.second.id, result));
        }
        try {
            bout.match.dispose();
        } finally {
            returnToQueue(bout.first, bout.second.id, now);
            returnToQueue(bout.second, bout.first.id, now);
            SuperRankManager.gI().releaseBotArena(bout.arena);
        }
    }

    private void returnToQueue(Entrant entrant, long opponent, long now) {
        entrant.bout = null;
        entrant.readyAt = now + REST_MS;
        entrant.previousOpponent = opponent;
        try {
            entrant.combat.stopMoving();
            if (canUsePlayer(entrant.player)) {
                entrant.combat.advancePvpCast(now);
                entrant.player.effectSkill.removeSkillEffectWhenDie();
                restoreVitals(entrant.player);
                if (entrants.containsKey(entrant.player)) {
                    transferToWaitingZone(entrant);
                }
            }
        } catch (RuntimeException e) {
            Logger.logException(AiTournament.class, e);
        }
    }

    private static void restoreVitals(Player player) {
        player.nPoint.stamina = player.nPoint.maxStamina;
        if (player.isDie()) {
            Service.gI().hsChar(player, player.nPoint.hpMax, player.nPoint.mpMax);
        } else {
            player.nPoint.setHp(player.nPoint.hpMax);
            player.nPoint.setMp(player.nPoint.mpMax);
            PlayerService.gI().sendInfoHpMp(player);
            Service.gI().reload_HP_NV(player);
        }
    }

    private static void moveToArena(Entrant entrant, Zone arena, int x) {
        entrant.combat.stopMoving();
        ChangeMapService.gI().changeMap(entrant.player, arena, x, 264);
    }

    private static Zone reserveArena() {
        var map = MapService.gI().getMapById(ARENA_MAP);
        if (map == null) {
            return null;
        }
        for (int i = SuperRankManager.firstBotArena(map.zones.size()); i < waitingZoneStart(map.zones.size()); i++) {
            Zone zone = map.zones.get(i);
            if (SuperRankManager.gI().tryReserveBotArena(zone)) {
                return zone;
            }
        }
        return null;
    }

    private static int waitingZoneStart(int zoneCount) {
        int firstArena = SuperRankManager.firstBotArena(zoneCount);
        int end = Math.min(firstArena + MAX_ARENAS, zoneCount);
        return end == zoneCount && end > firstArena + 1 ? end - 1 : end;
    }

    private static boolean isWaitingZone(Zone zone) {
        return zone != null && (zone.map.mapId == LOBBY_MAP || (zone.map.mapId == ARENA_MAP
                && zone.zoneId >= waitingZoneStart(zone.map.zones.size())));
    }

    private static void transferToWaitingZone(Entrant entrant) {
        var arenaMap = MapService.gI().getMapById(ARENA_MAP);
        Zone waiting = arenaMap == null ? null : findSeat(arenaMap.zones, waitingZoneStart(arenaMap.zones.size()));
        if (waiting == null) {
            var lobby = MapService.gI().getMapById(LOBBY_MAP);
            waiting = lobby == null ? null : findSeat(lobby.zones, 0);
        }
        if (waiting != null) {
            entrant.combat.stopMoving();
            int x = 245 + (int) Math.floorMod(entrant.player.id * 19, 250);
            int y = waiting.map.mapId == ARENA_MAP ? 360 : 336;
            ChangeMapService.gI().changeMap(entrant.player, waiting, x, y);
        }
    }

    private static Zone findSeat(List<Zone> zones, int start) {
        for (int i = start; i < zones.size(); i++) {
            Zone zone = zones.get(i);
            if (!zone.isFullPlayer() && zone.getNumOfPlayers() < zone.maxPlayer - 1) {
                return zone;
            }
        }
        return null;
    }

    private static boolean canUsePlayer(Player player) {
        return !player.beforeDispose && player.zone != null && player.location != null && player.nPoint != null
                && player.getSession() instanceof AiPlayerSession session && session.isConnected() && session.player == player;
    }

    private static final class Entrant {
        final Player player;
        final AiCombat combat;
        final long id;
        boolean registered;
        long readyAt;
        long nextTransferAt;
        long previousOpponent = -1;
        Bout bout;

        Entrant(Player player, AiCombat combat, long now) {
            this.player = player;
            this.combat = combat;
            this.id = player.id;
            this.readyAt = now;
        }
    }

    private record Bout(UUID id, Zone arena, AiTournamentMatch match, Entrant first, Entrant second) {}

    private record Settlement(UUID id, long firstId, long secondId, AiTournamentRankDAO.Result result) {}
}
