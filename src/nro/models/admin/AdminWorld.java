package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import nro.models.boss.Boss;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.consts.ConstPlayer;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.mob.Mob;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.utils.Logger;
import nro.models.utils.Util;

final class AdminWorld {
    private AdminWorld() {}

    static JsonObject view() {
        List<Player> online;
        synchronized (Client.PLAYER_STATE_LOCK) {
            online = List.copyOf(Client.gI().getPlayers());
        }
        JsonArray players = new JsonArray();
        for (Player player : online) {
            var marker = player.idMark;
            if (marker != null) {
                synchronized (marker) {
                    if (isOnline(player)) {
                        players.add(playerView(player));
                    }
                }
            }
        }

        JsonArray bosses = new JsonArray();
        for (Map map : MapService.gI().getAllMaps()) {
            for (Zone zone : map.zones) {
                for (Player actor : zone.getBosses()) {
                    var marker = actor.idMark;
                    if (marker != null) {
                        synchronized (marker) {
                            if (actor.zone == zone && !actor.beforeDispose && actor.location != null
                                    && actor.nPoint != null && actor.nPoint.hp > 0) {
                                bosses.add(bossView(actor, zone));
                            }
                        }
                    }
                }
                // Dungeon bosses are often mobs and never enter the humanoid boss manager.
                for (Mob mob : zone.mobs.toArray(Mob[]::new)) {
                    if (mob != null && mob.zone == zone && mob.isBigBoss() && mob.point != null
                            && mob.point.hp > 0 && mob.location != null) {
                        JsonObject row = actorView(mob.id, mob.name, zone, mob.location.x, mob.location.y,
                                mob.point.hp, mob.point.maxHp);
                        row.addProperty("actorType", "mob");
                        row.addProperty("adminSpawned", false);
                        row.addProperty("canWithdraw", false);
                        row.addProperty("encounterId", (String) null);
                        bosses.add(row);
                    }
                }
            }
        }
        JsonObject result = new JsonObject();
        result.add("players", players);
        result.add("bosses", bosses);
        return result;
    }

    static JsonObject action(JsonObject body) {
        String action = AdminOperations.string(body, "action", 24);
        String reason = body.has("reason") ? AdminOperations.string(body, "reason", 240).strip() : "";
        return switch (action) {
            case "recoverPlayer" -> recoverPlayer(AdminOperations.integer(body, "playerId", Integer.MAX_VALUE), reason);
            case "withdrawBoss" -> withdrawBoss(encounterId(body), reason);
            default -> throw new IllegalArgumentException("Thao tác quản trị bản đồ không hợp lệ.");
        };
    }

    private static JsonObject recoverPlayer(int id, String reason) {
        JsonObject before;
        JsonObject after;
        int account;
        String name;
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player player = Client.gI().getPlayer(id);
            var marker = player == null ? null : player.idMark;
            if (marker == null) {
                throw new IllegalArgumentException("Nhân vật này hiện không online.");
            }
            synchronized (marker) {
                if (!isOnline(player)) {
                    throw new IllegalArgumentException("Nhân vật này hiện không online.");
                }
                before = playerView(player);
                if (!before.get("canRecover").getAsBoolean()) {
                    throw new IllegalArgumentException(before.get("recoverBlockedReason").getAsString());
                }
                if (!ChangeMapService.gI().returnPlayerHome(player)) {
                    throw new IllegalStateException("Máy chủ chưa thể đưa nhân vật về nhà.");
                }
                after = playerView(player);
                account = player.getSession().userId;
                name = player.name;
            }
        }
        JsonObject result = result("Đã đưa " + name + " về " + after.get("mapName").getAsString() + ".", before, after);
        result.addProperty("playerId", id);
        recordAudit(result, "world.recoverPlayer", id, account, name,
                reason.isBlank() ? "Đưa nhân vật về nhà để thoát kẹt bản đồ." : reason, before, after);
        return result;
    }

    private static JsonObject withdrawBoss(UUID id, String reason) {
        var removed = BossManager.gI().withdrawAdminBoss(id);
        JsonObject before = new JsonObject();
        before.addProperty("id", removed.actorId());
        before.addProperty("encounterId", id.toString());
        before.addProperty("name", removed.name());
        before.addProperty("mapId", removed.mapId());
        before.addProperty("mapName", removed.mapName());
        before.addProperty("zoneId", removed.zoneId());
        before.addProperty("x", removed.x());
        before.addProperty("y", removed.y());
        before.addProperty("hp", removed.hp());
        before.addProperty("maxHp", removed.maxHp());
        before.addProperty("members", removed.members());
        JsonObject after = new JsonObject();
        after.addProperty("encounterId", id.toString());
        after.addProperty("active", false);
        JsonObject result = result("Đã thu hồi nhóm boss " + removed.name() + " tại " + removed.mapName()
                + ", khu " + removed.zoneId() + ".", before, after);
        result.addProperty("encounterId", id.toString());
        recordAudit(result, "world.withdrawBoss", null, null, null,
                reason.isBlank() ? "Thu hồi nhóm boss do quản trị triệu hồi." : reason, before, after);
        return result;
    }

    private static JsonObject playerView(Player player) {
        JsonObject row = actorView(player.id, player.name, player.zone, player.location.x, player.location.y,
                player.nPoint.hp, player.nPoint.hpMax);
        int safeMapId = homeMapId(player);
        Zone home = MapService.gI().getZoneByMapIDAndZoneID(safeMapId, 0);
        row.addProperty("safeMapId", safeMapId);
        row.addProperty("safeMapName", home == null ? null : home.map.mapName);
        String reason = null;
        if (home == null || home.map.mapWidth <= 0 || home.map.mapHeight <= 0) {
            reason = "Bản đồ nhà chưa sẵn sàng.";
        } else if (player.idNRNM != -1 && !Util.canDoWithTime(player.lastTimePickNRNM, 30_000)) {
            reason = "Nhân vật vừa nhặt Ngọc Rồng Namếc, cần đợi trước khi chuyển bản đồ.";
        }
        row.addProperty("canRecover", reason == null);
        row.addProperty("recoverBlockedReason", reason);
        return row;
    }

    private static JsonObject bossView(Player actor, Zone zone) {
        JsonObject row = actorView(actor.id, actor.name, zone, actor.location.x, actor.location.y,
                actor.nPoint.hp, actor.nPoint.hpMax);
        Boss boss = actor instanceof Boss instance ? instance : null;
        UUID encounterId = boss == null ? null : BossManager.gI().getAdminEncounterId(boss);
        row.addProperty("actorType", "boss");
        row.addProperty("adminSpawned", boss != null && boss.isAdminSpawn());
        row.addProperty("encounterId", encounterId == null ? null : encounterId.toString());
        row.addProperty("canWithdraw", encounterId != null);
        return row;
    }

    private static JsonObject actorView(long id, String name, Zone zone, int x, int y, int hp, int maxHp) {
        JsonObject row = new JsonObject();
        row.addProperty("id", id);
        row.addProperty("name", name);
        row.addProperty("mapId", zone == null ? -1 : zone.map.mapId);
        row.addProperty("mapName", zone == null ? null : zone.map.mapName);
        row.addProperty("zoneId", zone == null ? -1 : zone.zoneId);
        row.addProperty("x", x);
        row.addProperty("y", y);
        row.addProperty("hp", Math.max(0, hp));
        row.addProperty("maxHp", Math.max(0, maxHp));
        row.addProperty("positionValid", zone != null && zone.map.isPlayablePosition(x, y));
        return row;
    }

    private static boolean isOnline(Player player) {
        var session = player.getSession();
        return !player.beforeDispose && player.location != null && player.nPoint != null
                && session != null && session.player == player && session.joinedGame && session.isConnected();
    }

    private static int homeMapId(Player player) {
        return player.gender >= ConstPlayer.TRAI_DAT && player.gender <= ConstPlayer.XAYDA ? 21 + player.gender : -1;
    }

    private static UUID encounterId(JsonObject body) {
        String value = AdminOperations.string(body, "encounterId", 36);
        try {
            UUID id = UUID.fromString(value);
            if (value.equalsIgnoreCase(id.toString())) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // Short or malformed identifiers must never match a different encounter.
        }
        throw new IllegalArgumentException("Mã cuộc chạm trán không hợp lệ.");
    }

    private static JsonObject result(String message, JsonObject before, JsonObject after) {
        JsonObject result = new JsonObject();
        result.addProperty("message", message);
        result.add("before", before);
        result.add("after", after);
        return result;
    }

    private static void recordAudit(JsonObject result, String action, Integer playerId, Integer accountId,
                                    String character, String reason, JsonObject before, JsonObject after) {
        try {
            result.addProperty("auditId", AdminAudit.record(action, playerId, accountId, character, reason, before, after));
        } catch (SQLException | RuntimeException failure) {
            Logger.logException(AdminWorld.class, failure, "Không thể lưu nhật ký thao tác bản đồ");
            result.addProperty("auditWarning", "Thao tác đã thực hiện. Không thể ghi nhật ký vào cơ sở dữ liệu.");
        }
    }
}
