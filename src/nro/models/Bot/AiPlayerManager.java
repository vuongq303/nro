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
            SELECT ai.account_id, %s AS max_loadout
            FROM ai_player_account AS ai
            JOIN account AS a ON a.id = ai.account_id
            %s
            WHERE ai.enabled = 1 AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
            ORDER BY ai.account_id
            LIMIT ?
            """;
    private static final String BLACK_FLAG_ROSTER_SQL = ROSTER_SQL.formatted(
            "IF(flag.applied_loadout_version IS NULL, 0, flag.enabled)",
            "LEFT JOIN ai_black_flag_account AS flag ON flag.account_id = ai.account_id");
    private static final String ORIGINAL_ROSTER_SQL = ROSTER_SQL.formatted("0", "");

    private final int capacity;
    private final ScheduledExecutorService worker;
    private final Map<Integer, Actor> actors = new LinkedHashMap<>();
    private final AiTournament tournament = new AiTournament();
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
            synchronized (Client.PLAYER_STATE_LOCK) {
                tournament.update(now);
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
        Map<Integer, Boolean> enabled;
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
        for (var row : enabled.entrySet()) {
            Actor actor = actors.computeIfAbsent(row.getKey(), Actor::new);
            actor.maxLoadout = row.getValue();
        }
        actors.values().removeIf(actor -> !actor.enabled && actor.player == null);
        rotation = new ArrayList<>(actors.values());
        if (rotation.isEmpty() || cursor >= rotation.size()) {
            cursor = 0;
        }
    }

    private Map<Integer, Boolean> readRoster(Connection connection, String sql) throws SQLException {
        Map<Integer, Boolean> enabled = new LinkedHashMap<>();
        try (PreparedStatement query = connection.prepareStatement(sql)) {
            query.setInt(1, capacity);
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    enabled.put(rows.getInt("account_id"), rows.getBoolean("max_loadout"));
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
                    tournament.withdraw(actor.player, now);
                    actor.clear();
                    actor.nextActionAt = now + TAKEOVER_GRACE_MS;
                }
                if (!actor.enabled) {
                    disconnect(actor, now);
                    return saveAvailable;
                }
                if (actor.player == null) {
                    considerLogin(actor, current, now);
                    return saveAvailable;
                }
                if (actor.player.beforeDispose || actor.player.zone == null) {
                    disconnect(actor, now);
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
                        tournament.play(actor.player, now);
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
        Player joined = AiPlayerRepository.connect(actor.accountId, actor.maxLoadout);
        if (joined == null) {
            actor.nextActionAt = now + TAKEOVER_GRACE_MS;
            return;
        }
        actor.player = joined;
        actor.combat = new AiCombat(joined);
        tournament.enroll(joined, actor.combat, now);
        tournament.play(joined, now);
        actor.nextActionAt = now + delay(500, 1_200);
        actor.nextSaveAt = now + delay(25_000, 75_000);
    }

    private void disconnect(Actor actor, long now) {
        if (actor.player != null) {
            tournament.withdraw(actor.player, now);
            if (Client.gI().getPlayerByUser(actor.accountId) == actor.player) {
                Client.gI().kickSession(actor.player.getSession());
            }
        }
        actor.clear();
    }

    @Override
    public synchronized void close() {
        closed = true;
        worker.shutdown();
        synchronized (Client.PLAYER_STATE_LOCK) {
            long now = System.currentTimeMillis();
            tournament.close(now);
            for (Actor actor : actors.values()) {
                try {
                    disconnect(actor, now);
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

    private static final class Actor {
        final int accountId;
        boolean enabled = true;
        boolean maxLoadout;
        Player player;
        AiCombat combat;
        long nextActionAt;
        long nextSaveAt;

        Actor(int accountId) {
            this.accountId = accountId;
        }

        void clear() {
            if (combat != null) {
                combat.releaseMob();
                combat.stopMoving();
            }
            player = null;
            combat = null;
        }
    }
}
