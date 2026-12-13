package nro.models.Bot;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import nro.models.data.LocalManager;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.player.Pet;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.server.Maintenance;
import nro.models.server.Manager;
import nro.models.server.ServerManager;
import nro.models.utils.Logger;

/** Runs account-backed players in a bounded rotation alongside native world updates. */
public final class AiPlayerManager implements AutoCloseable {

    private static final long ROSTER_REFRESH_MS = 15_000;
    private static final long LOGIN_SPACING_MS = 300;
    private static final long TAKEOVER_GRACE_MS = 60_000;
    private static final int UPDATE_INTERVAL_MS = 50;
    private static final int DECISIONS_PER_TICK = 7;
    private static final int SAVE_SPACING_MS = 100;
    private static final String ROSTER_SQL = """
            SELECT ai.account_id, ai.profile, %s AS black_flag, %s AS gender
            FROM ai_player_account AS ai
            JOIN account AS a ON a.id = ai.account_id
            %s
            WHERE ai.enabled = 1 AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
            ORDER BY ai.account_id
            LIMIT ?
            """;
    private static final String BLACK_FLAG_ROSTER_SQL = ROSTER_SQL.formatted(
            "IF(flag.applied_loadout_version IS NULL, 0, flag.enabled)",
            "COALESCE((SELECT p.gender FROM player p WHERE p.account_id = ai.account_id ORDER BY p.id LIMIT 1), ai.preferred_gender)",
            "LEFT JOIN ai_black_flag_account AS flag ON flag.account_id = ai.account_id");
    private static final String ORIGINAL_ROSTER_SQL = ROSTER_SQL.formatted("0", "0", "");

    private final int capacity;
    private final ScheduledExecutorService worker;
    private final Map<Integer, Actor> actors = new LinkedHashMap<>();
    private final AiClans clans = new AiClans();
    private final AiInventory inventory = new AiInventory();
    private List<Actor> rotation = List.of();
    private int cursor;
    private long nextRefreshAt;
    private long nextLoginAt;
    private long nextSaveSlotAt;
    private boolean closed;

    private AiPlayerManager(int capacity) {
        this.capacity = capacity;
        this.worker = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "Account-backed AI players");
            thread.setDaemon(true);
            return thread;
        });
        worker.scheduleWithFixedDelay(this::tick, 1_000, UPDATE_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    public static AiPlayerManager start(int capacity) {
        if (capacity <= 0 || Manager.LOCAL) {
            return null;
        }
        return new AiPlayerManager(Math.min(capacity, 100));
    }

    private synchronized void tick() {
        if (closed || !ServerManager.isRunning || Maintenance.isRunning) {
            return;
        }
        try {
            long now = System.currentTimeMillis();
            if (now >= nextRefreshAt) {
                nextRefreshAt = now + ROSTER_REFRESH_MS;
                refreshRoster();
            }
            advanceMovements(now);
            boolean saveAvailable = now >= nextSaveSlotAt;
            int work = Math.min(rotation.size(), DECISIONS_PER_TICK);
            for (int i = 0; i < work; i++) {
                Actor actor = rotation.get(cursor);
                cursor = (cursor + 1) % rotation.size();
                saveAvailable = tickActor(actor, now, saveAvailable);
            }
        } catch (Exception e) {
            Logger.logException(AiPlayerManager.class, e);
        }
    }

    private void advanceMovements(long now) {
        for (Actor actor : rotation) {
            AiCombat combat = actor.combat;
            if (!actor.enabled || combat == null || !combat.hasMovement()) {
                continue;
            }
            synchronized (Client.PLAYER_STATE_LOCK) {
                try {
                    if (Client.gI().getPlayerByUser(actor.accountId) == actor.player) {
                        combat.advanceMovement(now);
                    } else {
                        combat.releaseMob();
                        combat.stopMoving();
                    }
                } catch (RuntimeException e) {
                    combat.releaseMob();
                    combat.stopMoving();
                    Logger.logException(AiPlayerManager.class, e);
                }
            }
        }
    }

    private void refreshRoster() throws SQLException {
        Map<Integer, RosterEntry> enabled;
        try (Connection connection = LocalManager.getConnection()) {
            try {
                enabled = readRoster(connection, BLACK_FLAG_ROSTER_SQL);
            } catch (SQLException error) {
                if (!"42S02".equals(error.getSQLState()) && !"42S22".equals(error.getSQLState())) {
                    throw error;
                }
                try {
                    enabled = readRoster(connection, ORIGINAL_ROSTER_SQL);
                } catch (SQLException originalError) {
                    if (!"42S02".equals(originalError.getSQLState())) {
                        throw originalError;
                    }
                    enabled = Map.of();
                }
            }
        }
        for (Actor actor : actors.values()) {
            actor.enabled = enabled.containsKey(actor.accountId);
        }
        Map<Integer, Integer> races = new LinkedHashMap<>();
        for (var row : enabled.entrySet()) {
            RosterEntry entry = row.getValue();
            Actor actor = actors.computeIfAbsent(row.getKey(), Actor::new);
            actor.profile = entry.profile() == null ? "adventurer" : entry.profile();
            actor.blackFlagEnabled = entry.blackFlag();
            if (actor.blackFlagEnabled) {
                races.put(actor.accountId, entry.gender());
            }
        }
        Map<Integer, AiVillageRoster.Placement> placements = AiVillageRoster.assign(races, AiVillagePatrol::botSeatsByZone);
        for (Actor actor : actors.values()) {
            actor.placement = placements.get(actor.accountId);
            if (actor.player != null && actor.player.getSession() instanceof AiPlayerSession session) {
                session.setVillagePvpMap(actor.placement == null ? -1 : actor.placement.village());
            }
        }
        actors.values().removeIf(actor -> !actor.enabled && actor.player == null);
        rotation = new ArrayList<>(actors.values());
        if (rotation.isEmpty() || cursor >= rotation.size()) {
            cursor = 0;
        }
    }

    private Map<Integer, RosterEntry> readRoster(Connection connection, String sql) throws SQLException {
        Map<Integer, RosterEntry> enabled = new LinkedHashMap<>();
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setInt(1, capacity);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    enabled.put(rows.getInt("account_id"),
                            new RosterEntry(rows.getString("profile"), rows.getBoolean("black_flag"), rows.getInt("gender")));
                }
            }
        }
        return enabled;
    }

    private boolean tickActor(Actor actor, long now, boolean saveAvailable) {
        if (actor.enabled && now < actor.nextActionAt && (!saveAvailable || actor.player == null || now < actor.nextSaveAt)) {
            return saveAvailable;
        }
        synchronized (Client.PLAYER_STATE_LOCK) {
            try {
                Player current = Client.gI().getPlayerByUser(actor.accountId);
                if (actor.player != null && current != actor.player) {
                    actor.clear();
                    actor.nextActionAt = now + TAKEOVER_GRACE_MS;
                }
                if (!actor.enabled) {
                    disconnect(actor);
                    return saveAvailable;
                }
                if (actor.player == null) {
                    considerLogin(actor, current, now);
                    return saveAvailable;
                }
                if (actor.player.beforeDispose || actor.player.zone == null) {
                    disconnect(actor);
                    actor.nextActionAt = now + TAKEOVER_GRACE_MS;
                    return saveAvailable;
                }
                if (saveAvailable && now >= actor.nextSaveAt) {
                    actor.nextSaveAt = now + delay(50_000, 75_000);
                    nextSaveSlotAt = now + SAVE_SPACING_MS;
                    saveAvailable = false;
                    AiPlayerRepository.save(actor.player);
                }
                if (now >= actor.nextActionAt) {
                    actor.nextActionAt = now + delay(450, 1_100);
                    actor.combat.beginDecision();
                    try {
                        play(actor, now);
                    } finally {
                        actor.combat.finishDecision();
                    }
                }
            } catch (Exception e) {
                if (actor.combat != null) {
                    actor.combat.releaseMob();
                    actor.combat.stopMoving();
                }
                actor.nextActionAt = now + 10_000;
                Logger.logException(AiPlayerManager.class, e);
            }
        }
        return saveAvailable;
    }

    private void considerLogin(Actor actor, Player current, long now) {
        if (current != null) {
            actor.nextActionAt = now + TAKEOVER_GRACE_MS;
            return;
        }
        if (now < actor.nextActionAt || now < nextLoginAt
                || Client.gI().getPlayers().size() >= Math.max(0, Manager.MAX_PLAYER - 1)) {
            return;
        }
        nextLoginAt = now + LOGIN_SPACING_MS;
        Player joined = AiPlayerRepository.connect(actor.accountId, actor.blackFlagEnabled);
        if (joined == null) {
            actor.nextActionAt = now + TAKEOVER_GRACE_MS;
            return;
        }
        actor.player = joined;
        actor.combat = new AiCombat(joined);
        if (actor.blackFlagEnabled) {
            actor.blackFlag = new AiBlackFlag();
            actor.combat.setBlackFlagEnabled(true);
            ((AiPlayerSession) joined.getSession()).setVillagePvpMap(actor.placement.village());
        }
        actor.progression = new AiProgression();
        actor.magicTree = new AiMagicTree();
        actor.equipmentShop = new AiEquipmentShop();
        actor.nextActionAt = now + delay(500, 3_000);
        actor.nextSaveAt = now + delay(25_000, 75_000);
        actor.nextEquipmentAt = now + delay(3_000, 15_000);
        actor.nextTrainingAt = now + delay(6_000, 12_000);
        actor.nextSocialAt = now + delay(10_000, 35_000);
        actor.nextDuelAt = now + delay(45_000, 150_000);
        actor.nextFarmAt = now + delay(15_000, 30_000);
        actor.farmUntil = 0;
    }

    private void play(Actor actor, long now) {
        Player player = actor.player;
        AiPlayerSession session = (AiPlayerSession) player.getSession();
        if (!actor.blackFlagEnabled && actor.blackFlag != null) {
            session.clearVillagePk(player);
            actor.blackFlag.disable(player);
            actor.blackFlag = null;
            actor.combat.setBlackFlagEnabled(false);
        }
        if (player.isDie()) {
            if (actor.diedAt == 0) {
                actor.diedAt = now;
            }
            if (now - actor.diedAt > 4_000) {
                int home = MapService.gI().isMapMaBu(player.zone.map.mapId) ? 114 : player.gender + 21;
                ChangeMapService.gI().changeMapBySpaceShip(player, home, 0, -1);
                actor.nextActionAt = now + delay(3_000, 6_000);
            }
            return;
        }
        actor.diedAt = 0;
        if (actor.blackFlag != null) {
            session.syncVillagePk(player);
        }
        if (actor.combat.advancePvpCast(now)) {
            if (actor.blackFlag != null) {
                actor.blackFlag.renewPursuit(player, now);
            }
            return;
        }
        if (actor.blackFlag != null) {
            AiArenaDisciple.fuse(player);
        }
        if (actor.combat.recover() || actor.combat.fightDuel()) {
            return;
        }
        AiVillageRoster.Placement placement = actor.placement;
        if (actor.blackFlag != null && placement != null
                && actor.blackFlag.update(player, actor.combat, now, placement.village(), placement.zone(), placement.slot())) {
            session.syncVillagePk(player);
            return;
        }
        if (now >= actor.nextEquipmentAt) {
            actor.nextEquipmentAt = now + delay(7_000, 18_000);
            if (player.pet != null && player.pet.typePet == 0 && player.pet.getStatus() == Pet.FOLLOW
                    && !MapService.gI().isMapOffline(player.zone.map.mapId)) {
                player.pet.changeStatus(Pet.ATTACK);
            }
            if (actor.blackFlag == null && inventory.equip(player, actor.profile)) {
                return;
            }
        }
        if (now >= actor.nextTrainingAt) {
            actor.nextTrainingAt = now + delay(5_000, 11_000);
            if (actor.progression.train(player, actor.combat, actor.profile) != null) {
                return;
            }
        }
        if (now >= actor.nextSocialAt) {
            actor.nextSocialAt = now + delay(20_000, 45_000);
            clans.update(player, activePlayers());
        }
        int mainTask = player.playerTask == null || player.playerTask.taskMain == null ? -1 : player.playerTask.taskMain.id;
        boolean starter = mainTask < 3;
        if (mainTask > 0 && actor.combat.loot(actor.profile)) {
            return;
        }
        if (!starter && (actor.magicTree.update(player, actor.combat, actor.profile)
                || actor.blackFlag == null && actor.equipmentShop.update(player, actor.combat, actor.profile))) {
            return;
        }
        if (!starter && now >= actor.nextDuelAt && "fighter".equals(actor.profile)) {
            if (tryDuel(actor, now)) {
                return;
            }
        }
        if (!starter && actor.progression.seekDisciple(player, actor.combat)) {
            return;
        }
        if (!starter && "support".equals(actor.profile) && clans.task(player, actor.combat)) {
            return;
        }
        if (!starter && "farmer".equals(actor.profile) && farmSession(actor, now) && actor.combat.farm()) {
            return;
        }
        if (actor.progression.main(player, actor.combat) != null) {
            return;
        }
        if (!starter && actor.progression.daily(player, actor.combat) != null) {
            return;
        }
        actor.combat.farm();
    }

    private boolean farmSession(Actor actor, long now) {
        if (now >= actor.nextFarmAt) {
            actor.farmUntil = now + delay(12_000, 25_000);
            actor.nextFarmAt = actor.farmUntil + delay(35_000, 70_000);
        }
        return now < actor.farmUntil;
    }

    private boolean tryDuel(Actor actor, long now) {
        actor.nextDuelAt = now + delay(20_000, 45_000);
        for (Actor opponent : rotation) {
            if (opponent != actor && opponent.enabled && opponent.player != null
                    && opponent.player.zone == actor.player.zone && now >= opponent.nextDuelAt
                    && Client.gI().getPlayerByUser(opponent.accountId) == opponent.player
                    && actor.combat.duel(opponent.combat)) {
                actor.nextDuelAt = now + delay(90_000, 180_000);
                opponent.nextDuelAt = actor.nextDuelAt;
                return true;
            }
        }
        return false;
    }

    private List<Player> activePlayers() {
        List<Player> available = new ArrayList<>();
        for (Actor actor : rotation) {
            if (actor.enabled && actor.player != null && Client.gI().getPlayerByUser(actor.accountId) == actor.player) {
                available.add(actor.player);
            }
        }
        return available;
    }

    private void disconnect(Actor actor) {
        if (actor.player != null && Client.gI().getPlayerByUser(actor.accountId) == actor.player) {
            Client.gI().kickSession(actor.player.getSession());
        }
        actor.clear();
    }

    @Override
    public synchronized void close() {
        closed = true;
        worker.shutdown();
        synchronized (Client.PLAYER_STATE_LOCK) {
            for (Actor actor : actors.values()) {
                try {
                    disconnect(actor);
                } catch (Exception e) {
                    Logger.logException(AiPlayerManager.class, e);
                }
            }
        }
        actors.clear();
        rotation = List.of();
    }

    private static int delay(int min, int max) {
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    private record RosterEntry(String profile, boolean blackFlag, int gender) {}

    private static final class Actor {
        final int accountId;
        boolean enabled = true;
        boolean blackFlagEnabled;
        AiVillageRoster.Placement placement;
        String profile;
        Player player;
        AiCombat combat;
        AiBlackFlag blackFlag;
        AiProgression progression;
        AiMagicTree magicTree;
        AiEquipmentShop equipmentShop;
        long nextActionAt;
        long nextSaveAt;
        long nextEquipmentAt;
        long nextTrainingAt;
        long nextSocialAt;
        long nextDuelAt;
        long nextFarmAt;
        long farmUntil;
        long diedAt;

        Actor(int accountId) {
            this.accountId = accountId;
        }

        void clear() {
            if (player != null) {
                AiPvpTargets.release(player);
            }
            if (combat != null) {
                combat.releaseMob();
            }
            player = null;
            combat = null;
            blackFlag = null;
            progression = null;
            magicTree = null;
            equipmentShop = null;
            diedAt = 0;
        }
    }
}
