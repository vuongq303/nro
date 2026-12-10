package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import nro.models.data.LocalManager;
import nro.models.map.Map;
import nro.models.map.service.MapService;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.server.Manager;
import nro.models.services.TaskService;
import nro.models.task.SubTaskMain;
import nro.models.task.TaskMain;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

final class AdminTaskCatalog {

    // The three native branches require these monsters in different orders.
    private static final int[][] TRIAL_MAPS = {{2, 9, 16}, {9, 2, 16}, {16, 2, 9}};

    private AdminTaskCatalog() {
    }

    static JsonObject forPlayer(int id) throws SQLException {
        byte gender;
        Position current;
        synchronized (Client.PLAYER_STATE_LOCK) {
            Player live = Client.gI().getPlayer(id);
            try (Connection connection = LocalManager.getConnection();
                 PreparedStatement statement = connection.prepareStatement("SELECT gender, data_task FROM player WHERE id = ?")) {
                statement.setInt(1, id);
                try (ResultSet row = statement.executeQuery()) {
                    if (!row.next()) {
                        throw new IllegalArgumentException("Không tìm thấy nhân vật.");
                    }
                    gender = live == null ? row.getByte("gender") : live.gender;
                    current = position(live, row.getString("data_task"));
                }
            }
        }
        JsonObject result = list(gender);
        JsonObject progress = new JsonObject();
        progress.addProperty("id", current.id());
        progress.addProperty("index", current.index());
        progress.addProperty("count", current.count());
        result.add("current", progress);
        return result;
    }

    static JsonObject list(byte gender) {
        if (gender < 0 || gender > 2) {
            throw new IllegalArgumentException("Hành tinh phải là Trái Đất, Namếc hoặc Xayda.");
        }
        List<Integer> ids = Manager.TASKS.stream().map(task -> task.id).distinct().sorted().toList();
        JsonArray tasks = new JsonArray();
        for (int id : ids) {
            TaskMain task = TaskService.gI().findTaskMainById(id, gender);
            if (task == null) {
                continue;
            }
            boolean terminal = !task.subTasks.isEmpty() && task.subTasks.stream().allMatch(step -> step.maxCount < 0);
            Integer planet = id >= 4 && id <= 6 ? id - 4 : null;
            int next = id == 3 ? (gender + 4) : planet != null ? 7 : id + 1;
            JsonObject entry = new JsonObject();
            entry.addProperty("id", id);
            entry.addProperty("name", terminal && "..".equals(task.name) ? "Hoàn thành nhiệm vụ chính" : task.name);
            entry.addProperty("detail", task.detail);
            entry.addProperty("planet", planet);
            entry.addProperty("inStory", planet == null || planet == gender);
            entry.addProperty("nextId", !terminal && ids.contains(next) ? next : null);
            entry.addProperty("terminal", terminal);

            JsonArray steps = new JsonArray();
            for (int index = 0; index < task.subTasks.size(); index++) {
                steps.add(describeStep(task.subTasks.get(index), id, index, gender));
            }
            entry.add("steps", steps);
            tasks.add(entry);
        }
        JsonObject result = new JsonObject();
        result.addProperty("gender", gender);
        result.add("tasks", tasks);
        return result;
    }

    static Position position(Player live, String saved) {
        TaskMain liveTask = live == null || live.playerTask == null ? null : live.playerTask.taskMain;
        if (liveTask != null) {
            int index = liveTask.index;
            if (index < 0 || index >= liveTask.subTasks.size()) {
                throw new IllegalArgumentException("Tiến độ nhiệm vụ vừa thay đổi. Hãy tải lại rồi thử lại.");
            }
            return new Position(liveTask.id, index, liveTask.subTasks.get(index).count, liveTask.lastTime);
        }
        if (saved != null) {
            try {
                JsonElement decoded = new JsonParser().parse(saved);
                if (decoded.isJsonArray() && decoded.getAsJsonArray().size() >= 3) {
                    JsonArray stored = decoded.getAsJsonArray();
                    int id = Byte.parseByte(stored.get(0).getAsString());
                    int index = Byte.parseByte(stored.get(1).getAsString());
                    int count = Short.parseShort(stored.get(2).getAsString());
                    long lastTime = stored.size() > 3 ? Long.parseLong(stored.get(3).getAsString()) : 0L;
                    if (id >= 0 && index >= 0 && count >= 0 && Manager.TASKS.stream()
                            .anyMatch(task -> task.id == id && index < task.subTasks.size())) {
                        return new Position(id, index, count, lastTime);
                    }
                }
            } catch (JsonParseException | NumberFormatException | IllegalStateException | UnsupportedOperationException invalid) {
                // The picker can replace a malformed saved quest with a valid task and step.
            }
        }
        return new Position(-1, 0, 0, 0L);
    }

    private static JsonObject describeStep(SubTaskMain step, int id, int index, byte gender) {
        int mapId = objectiveMap(step.mapId, id, index, gender);
        Map map = mapId < 0 ? null : MapService.gI().getMapById(mapId);
        String npcName = step.npcId < 0 ? null : Manager.NPC_TEMPLATES.stream()
                .filter(npc -> npc.id == step.npcId).map(npc -> npc.name).findFirst().orElse(null);
        JsonObject result = new JsonObject();
        result.addProperty("index", index);
        result.addProperty("name", step.name);
        result.addProperty("count", step.maxCount);
        result.addProperty("mapId", mapId);
        result.addProperty("mapName", map == null ? null : map.mapName);
        result.addProperty("npcId", step.npcId);
        result.addProperty("npcName", npcName);
        result.addProperty("notify", step.notify);
        if (step.mapId != mapId) {
            result.addProperty("hintMapId", step.mapId);
        }
        String guide = guide(id, index, step.maxCount);
        if (guide != null) {
            result.addProperty("guide", guide);
        }
        return result;
    }

    private static int objectiveMap(int hintedMap, int id, int index, byte gender) {
        if (id == 0 && index == 0) return 39 + gender;
        if (id == 1 && index == 0) return 7 * gender;
        if (id == 3 && index == 1) return 42 + gender;
        if (id >= 4 && id <= 6 && index < 3) return TRIAL_MAPS[id - 4][index];
        if (id == 23 && index == 0) return 93;
        if (id == 27 && index == 2) return 103;
        if (id == 28 && (index == 0 || index == 7)) return 52;
        return hintedMap;
    }

    private static String guide(int id, int index, int count) {
        if (id == 0 && index == 0) return "Đi tới mũi tên ở vách núi khởi đầu, sau đó vào nhà qua lối đi bên phải.";
        if (id == 0 && index == 3) return "Mở rương đồ và lấy Rađa ra khỏi rương.";
        if (id == 0 && index == 4) return "Mở menu cây đậu thần rồi chọn Thu hoạch.";
        if (id == 2 && index == 0) return "Đánh quái thường ở đồi của hành tinh và nhặt đủ " + count + " đùi gà rơi ra.";
        if (id == 3 && index == 1) return "Đến vách núi từ làng, rồi nhặt em bé cạnh vật thể lạ.";
        if (id == 23 && index == 0) return "Bước này được tính khi vào Thành phố phía nam (map 93).";
        if (id == 27 && index == 0) return "Gặp Thần Mèo ở Tháp Karin (map 46) để hoàn thành bước này. Kiểm tra khi nâng sức đánh yêu cầu 35.000, cao hơn trần sức đánh gốc 26.000.";
        if (id == 27 && index == 1) return "Theo số lượng nhiệm vụ hiện tại, nhặt " + count + " Capsule kì bí.";
        if (id == 28 && index >= 1 && index <= 6) return "Hoàn thành đủ " + count + " lượt hạ mục tiêu ở đúng tầng.";
        return null;
    }

    record Position(int id, int index, int count, long lastTime) {
        JsonArray serialize() {
            JsonArray result = new JsonArray();
            result.add(id);
            result.add(index);
            result.add(count);
            result.add(lastTime);
            return result;
        }
    }
}
