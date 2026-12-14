package nro.models.database;

import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import nro.models.Bot.AiPlayerSession;
import nro.models.data.LocalManager;
import nro.models.player.Player;

/** Persists standings and exactly-once settlements for the account-backed bot tournament. */
public final class AiTournamentRankDAO {

    public enum Result {
        FIRST_WIN, SECOND_WIN, DRAW
    }

    public record Entry(int playerId, String name, int rating, long wins, long losses, long draws,
            short head, short body, short leg) {}

    private static final int INITIAL_RATING = 1_000;
    private static final int ELO_K = 32;
    private static final String ENTRY_FIELDS = "player_id, name, rating, wins, losses, draws, head, body, leg";
    private static volatile boolean schemaReady;

    private AiTournamentRankDAO() {}

    public static synchronized void ensureSchema() throws SQLException {
        if (schemaReady) {
            return;
        }
        try (Connection connection = LocalManager.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS nro_ai_tournament_rank (
                        player_id INT NOT NULL PRIMARY KEY,
                        name VARCHAR(64) NOT NULL,
                        rating INT NOT NULL,
                        wins BIGINT NOT NULL DEFAULT 0,
                        losses BIGINT NOT NULL DEFAULT 0,
                        draws BIGINT NOT NULL DEFAULT 0,
                        head SMALLINT NOT NULL,
                        body SMALLINT NOT NULL,
                        leg SMALLINT NOT NULL,
                        KEY ranking (rating, wins, player_id)
                    ) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS nro_ai_tournament_result (
                        match_id BINARY(16) NOT NULL PRIMARY KEY,
                        lower_id INT NOT NULL,
                        higher_id INT NOT NULL,
                        lower_outcome TINYINT NOT NULL
                    ) ENGINE=InnoDB
                    """);
        }
        schemaReady = true;
    }

    public static Entry register(Player player) throws SQLException {
        if (player == null || !(player.getSession() instanceof AiPlayerSession)) {
            throw new IllegalArgumentException("Chỉ nhân vật AI có thể được ghi vào bảng đấu.");
        }
        int id = playerId(player.id);
        String name = Objects.requireNonNull(player.name);
        short head = player.getHead();
        short body = player.getBody();
        short leg = player.getLeg();
        verifySchema();
        try (Connection connection = LocalManager.getConnection();
                PreparedStatement upsert = connection.prepareStatement("""
                        INSERT INTO nro_ai_tournament_rank (player_id, name, rating, head, body, leg)
                        VALUES (?, ?, ?, ?, ?, ?)
                        ON DUPLICATE KEY UPDATE name = ?, head = ?, body = ?, leg = ?
                        """)) {
            upsert.setInt(1, id);
            upsert.setString(2, name);
            upsert.setInt(3, INITIAL_RATING);
            upsert.setShort(4, head);
            upsert.setShort(5, body);
            upsert.setShort(6, leg);
            upsert.setString(7, name);
            upsert.setShort(8, head);
            upsert.setShort(9, body);
            upsert.setShort(10, leg);
            upsert.executeUpdate();
            return readEntry(connection, id, false);
        }
    }

    /** Returns false if the same result was already committed under this match ID. */
    public static boolean recordMatch(UUID matchId, long firstId, long secondId, Result result) throws SQLException {
        int first = playerId(firstId);
        int second = playerId(secondId);
        if (first == second) {
            throw new IllegalArgumentException("Hai đấu thủ phải là hai nhân vật AI khác nhau.");
        }
        int lower = Math.min(first, second);
        int higher = Math.max(first, second);
        int outcome = switch (result) {
            case FIRST_WIN -> first == lower ? 1 : -1;
            case SECOND_WIN -> second == lower ? 1 : -1;
            case DRAW -> 0;
        };
        byte[] key = ByteBuffer.allocate(16).putLong(matchId.getMostSignificantBits())
                .putLong(matchId.getLeastSignificantBits()).array();
        verifySchema();
        try (Connection connection = LocalManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!insertResult(connection, key, lower, higher, outcome)) {
                    connection.rollback();
                    return false;
                }
                Entry a = readEntry(connection, lower, true);
                Entry b = readEntry(connection, higher, true);
                double expected = 1.0 / (1.0 + Math.pow(10.0, ((double) b.rating - a.rating) / 400.0));
                double actual = (outcome + 1) / 2.0;
                int delta = (int) Math.round(ELO_K * (actual - expected));
                try (PreparedStatement update = connection.prepareStatement("""
                        UPDATE nro_ai_tournament_rank
                        SET rating = ?, wins = wins + ?, losses = losses + ?, draws = draws + ?
                        WHERE player_id = ?
                        """)) {
                    updateEntry(update, a, delta, outcome);
                    updateEntry(update, b, -delta, -outcome);
                }
                connection.commit();
                return true;
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }

    public static List<Entry> top(int limit) throws SQLException {
        if (limit <= 0) {
            return List.of();
        }
        verifySchema();
        try (Connection connection = LocalManager.getConnection();
                PreparedStatement query = connection.prepareStatement("""
                        SELECT %s FROM nro_ai_tournament_rank
                        ORDER BY rating DESC, wins DESC, player_id ASC
                        LIMIT ?
                        """.formatted(ENTRY_FIELDS))) {
            query.setInt(1, Math.min(limit, 100));
            List<Entry> entries = new ArrayList<>();
            try (ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    entries.add(entry(rows));
                }
            }
            return List.copyOf(entries);
        }
    }

    private static void verifySchema() throws SQLException {
        if (!schemaReady) {
            ensureSchema();
        }
    }

    private static boolean insertResult(Connection connection, byte[] key, int lower, int higher, int outcome)
            throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                INSERT INTO nro_ai_tournament_result (match_id, lower_id, higher_id, lower_outcome)
                VALUES (?, ?, ?, ?)
                """)) {
            insert.setBytes(1, key);
            insert.setInt(2, lower);
            insert.setInt(3, higher);
            insert.setInt(4, outcome);
            insert.executeUpdate();
            return true;
        } catch (SQLException failure) {
            if (failure.getErrorCode() != 1062) {
                throw failure;
            }
        }
        try (PreparedStatement query = connection.prepareStatement("""
                SELECT lower_id, higher_id, lower_outcome FROM nro_ai_tournament_result
                WHERE match_id = ?
                """)) {
            query.setBytes(1, key);
            try (ResultSet row = query.executeQuery()) {
                if (row.next() && row.getInt(1) == lower && row.getInt(2) == higher && row.getInt(3) == outcome) {
                    return false;
                }
            }
        }
        throw new SQLException("Mã trận đấu AI đã tồn tại với kết quả khác.", "23000");
    }

    private static Entry readEntry(Connection connection, int id, boolean lock) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement("SELECT " + ENTRY_FIELDS
                + " FROM nro_ai_tournament_rank WHERE player_id = ?" + (lock ? " FOR UPDATE" : ""))) {
            query.setInt(1, id);
            try (ResultSet row = query.executeQuery()) {
                if (row.next()) {
                    return entry(row);
                }
            }
        }
        throw new SQLException("Nhân vật AI chưa đăng ký thi đấu.", "23000");
    }

    private static Entry entry(ResultSet row) throws SQLException {
        return new Entry(row.getInt(1), row.getString(2), row.getInt(3), row.getLong(4), row.getLong(5), row.getLong(6),
                row.getShort(7), row.getShort(8), row.getShort(9));
    }

    private static void updateEntry(PreparedStatement update, Entry entry, int delta, int outcome) throws SQLException {
        update.setInt(1, (int) Math.max(0, Math.min(Integer.MAX_VALUE, (long) entry.rating + delta)));
        update.setInt(2, outcome == 1 ? 1 : 0);
        update.setInt(3, outcome == -1 ? 1 : 0);
        update.setInt(4, outcome == 0 ? 1 : 0);
        update.setInt(5, entry.playerId);
        update.executeUpdate();
    }

    private static int playerId(long value) {
        if (value <= 0 || value > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Mã nhân vật AI không hợp lệ.");
        }
        return (int) value;
    }
}
