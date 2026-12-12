package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import nro.models.consts.ConstNpc;
import nro.models.consts.ConstTask;
import nro.models.data.LocalManager;
import nro.models.map.Map;
import nro.models.map.service.MapService;
import nro.models.player.Player;
import nro.models.player_badges.BagesTemplate;
import nro.models.player_system.Template.AchievementTemplate;
import nro.models.player_system.Template.ItemTemplate;
import nro.models.server.Client;
import nro.models.server.Manager;
import nro.models.services.TaskService;
import nro.models.services_dungeon.MajinBuuService;
import nro.models.task.BadgesTaskTemplate;
import nro.models.task.SubTaskMain;
import nro.models.task.TaskMain;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;

final class AdminTaskCatalog {

    // The three native branches require these monsters in different orders.
    private static final int[][] TRIAL_MAPS = {{2, 9, 16}, {9, 2, 16}, {16, 2, 9}};
    private static final int[] MENTOR_MAPS = {5, 13, 20};
    private static final int[] HOME_NPCS = {ConstNpc.ONG_GOHAN, ConstNpc.ONG_MOORI, ConstNpc.ONG_PARAGUS};
    private static final int[] MENTOR_NPCS = {ConstNpc.QUY_LAO_KAME, ConstNpc.TRUONG_LAO_GURU, ConstNpc.VUA_VEGETA};
    private static final int[] FIRST_DRAGON_BALL_MAPS = {12, 18, 4};
    private static final int[] MABU_MAPS = {52, 114, 115, 117, 118, 119, 120, 52};
    private static final int[] FIDE_MOB_MAPS = {68, 69, 70, 71, 72};
    private static final String[] ACHIEVEMENT_RANKS = {"Siêu nhân", "Siêu Namếc", "Siêu Xayda"};
    private static final String[] VILLAGE_MERCHANTS = {"Bunma", "Dende", "Appule"};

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
        JsonObject result = list(gender, true);
        JsonObject progress = new JsonObject();
        progress.addProperty("id", current.id());
        progress.addProperty("index", current.index());
        progress.addProperty("count", current.count());
        result.add("current", progress);
        return result;
    }

    static JsonObject list(byte gender) {
        return list(gender, false);
    }

    private static JsonObject list(byte gender, boolean usePlayerHome) {
        if (gender < 0 || gender > 2) {
            throw new IllegalArgumentException("Hành tinh phải là Trái Đất, Namếc hoặc Xayda.");
        }
        List<Integer> ids = Manager.TASKS.stream().map(task -> task.id).distinct().sorted().toList();
        JsonArray tasks = new JsonArray();
        for (int id : ids) {
            Integer planet = branchPlanet(id);
            byte taskGender = usePlayerHome || planet == null ? gender : planet.byteValue();
            TaskMain task = TaskService.gI().findTaskMainById(id, taskGender);
            if (task == null) {
                continue;
            }
            boolean terminal = !task.subTasks.isEmpty() && task.subTasks.stream().allMatch(step -> step.maxCount < 0);
            int next = id == 3 ? (gender + 4) : planet != null ? 7 : id + 1;
            JsonObject entry = new JsonObject();
            entry.addProperty("id", id);
            entry.addProperty("name", terminal && "..".equals(task.name) ? "Hoàn thành nhiệm vụ chính" : task.name);
            entry.addProperty("detail", task.detail);
            entry.addProperty("planet", planet);
            entry.addProperty("inStory", planet == null || planet == gender);
            entry.addProperty("skipAllowed", id >= 0 && id <= Byte.MAX_VALUE && !task.subTasks.isEmpty());
            entry.addProperty("nextId", !terminal && ids.contains(next) ? next : null);
            entry.addProperty("terminal", terminal);

            JsonArray steps = new JsonArray();
            for (int index = 0; index < task.subTasks.size(); index++) {
                steps.add(describeStep(task.subTasks.get(index), id, index, taskGender));
            }
            entry.add("steps", steps);
            tasks.add(entry);
        }
        JsonObject result = new JsonObject();
        result.addProperty("gender", gender);
        result.add("tasks", tasks);
        JsonArray sideTasks = new JsonArray();
        Manager.SIDE_TASKS_TEMPLATE.stream().sorted(Comparator.comparingInt(task -> task.id)).forEach(task ->
                sideTasks.add(repeatTask(task.id, task.name, task.count, ConstTask.HARD)));
        result.add("sideTasks", sideTasks);
        JsonArray clanTasks = new JsonArray();
        Manager.CLAN_TASKS_TEMPLATE.stream().sorted(Comparator.comparingInt(task -> task.id)).forEach(task ->
                clanTasks.add(repeatTask(task.id, task.name, task.count, ConstTask.HELL)));
        result.add("clanTasks", clanTasks);
        JsonArray badgeTasks = new JsonArray();
        Manager.TASKS_BADGES_TEMPLATE.stream().sorted(Comparator.comparingInt(task -> task.id)).forEach(task ->
                badgeTasks.add(badgeTask(task)));
        result.add("badgeTasks", badgeTasks);
        result.add("achievementTasks", achievementTasks(gender));
        JsonObject limits = new JsonObject();
        limits.addProperty("sidePerDay", ConstTask.MAX_SIDE_TASK);
        limits.addProperty("clanPerDay", ConstTask.MAX_CLAN_TASK);
        result.add("limits", limits);
        return result;
    }

    private static Integer branchPlanet(int id) {
        return id >= 4 && id <= 6 ? id - 4 : null;
    }

    private static JsonObject repeatTask(int id, String name, int[][] targets, int highestAvailableLevel) {
        JsonObject task = new JsonObject();
        task.addProperty("id", id);
        task.addProperty("name", name == null ? null : name.replace("%1", "…"));
        JsonArray levels = new JsonArray();
        for (int level = 0; level < targets.length; level++) {
            JsonObject range = new JsonObject();
            range.addProperty("level", level);
            range.addProperty("min", targets[level][0]);
            range.addProperty("max", targets[level][1]);
            range.addProperty("available", level <= highestAvailableLevel);
            levels.add(range);
        }
        task.add("levels", levels);
        return task;
    }

    private static JsonObject badgeTask(BadgesTaskTemplate template) {
        JsonObject task = new JsonObject();
        task.addProperty("id", template.id);
        task.addProperty("name", template.name);
        task.addProperty("count", template.count);
        task.addProperty("rewardEffectId", template.idbadgesReward);
        task.addProperty("rewardDays", 30);
        int itemId = BagesTemplate.findIdItemByIdIdEffect(template.idbadgesReward);
        ItemTemplate item = itemId >= 0 && itemId < Manager.ITEM_TEMPLATES.size()
                ? Manager.ITEM_TEMPLATES.get(itemId) : null;
        task.addProperty("rewardItemId", itemId < 0 ? null : itemId);
        task.addProperty("rewardItemName", item == null ? null : item.name);
        return task;
    }

    private static JsonArray achievementTasks(byte gender) {
        JsonArray tasks = new JsonArray();
        for (int id = 0; id < Manager.ACHIEVEMENT_TEMPLATE.size(); id++) {
            AchievementTemplate template = Manager.ACHIEVEMENT_TEMPLATE.get(id);
            JsonObject task = new JsonObject();
            task.addProperty("id", id);
            task.addProperty("name", template.info1);
            task.addProperty("detail", template.info2.replace("%1", ACHIEVEMENT_RANKS[gender])
                    .replace("%2", VILLAGE_MERCHANTS[gender]));
            task.addProperty("count", template.maxCount);
            task.addProperty("rewardGem", template.money);
            tasks.add(task);
        }
        return tasks;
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
        int npcId = objectiveNpc(step.npcId, id, index, gender);
        String npcName = npcId < 0 ? null : Manager.NPC_TEMPLATES.stream()
                .filter(npc -> npc.id == npcId).map(npc -> npc.name).findFirst().orElse(null);
        JsonObject result = new JsonObject();
        result.addProperty("index", index);
        if (id == 27 && index == 0) {
            result.addProperty("name", "Gặp Thần Mèo hoặc nâng sức đánh gốc lên 35.000");
            result.addProperty("hintName", step.name);
        } else {
            result.addProperty("name", step.name);
        }
        result.addProperty("count", step.maxCount);
        result.addProperty("mapId", mapId);
        result.addProperty("mapName", map == null ? null : map.mapName);
        result.addProperty("npcId", npcId);
        result.addProperty("npcName", npcName);
        result.addProperty("notify", step.notify);
        if (step.mapId != mapId) {
            result.addProperty("hintMapId", step.mapId);
        }
        if (step.npcId != npcId) {
            result.addProperty("hintNpcId", step.npcId);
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
        if (id == 8 && index == 1) return FIRST_DRAGON_BALL_MAPS[gender];
        if (id == 11 && index == 3) return 21 + gender;
        if (id == 13 && index == 0) return MENTOR_MAPS[gender];
        if (id == 18 && index <= 4) return FIDE_MOB_MAPS[index];
        if ((id == 18 && index == 5) || (id == 19 && index == 3) || (id == 20 && index == 6)
                || (id == 21 && index == 4)) return MENTOR_MAPS[gender];
        if (id == 22 && index == 4) return 92;
        if (id == 23) {
            if (index == 0) return 93;
            if (index == 2) return -1;
            if (index == 3) return 94;
        }
        if (id == 24 && index <= 3) return 104;
        if (id == 25 && (index == 0 || index == 4)) return 97;
        if (id == 26 && index <= 4) return 100;
        if (id == 27 && index == 0) return 46;
        if (id == 27 && index >= 2 && index <= 4) return 103;
        if (id == 28 && index < MABU_MAPS.length) return MABU_MAPS[index];
        return hintedMap;
    }

    private static int objectiveNpc(int hintedNpc, int id, int index, byte gender) {
        if (id == 11 && index == 3) return HOME_NPCS[gender];
        if (id == 13 && index == 0) return MENTOR_NPCS[gender];
        if (id == 27 && index == 0) return ConstNpc.THAN_MEO_KARIN;
        return hintedNpc;
    }

    private static String guide(int id, int index, int count) {
        if (id == 0 && index == 0) return "Đi tới mũi tên ở vách núi khởi đầu, sau đó vào nhà qua lối đi bên phải.";
        if (id == 0 && index == 3) return "Mở rương đồ và lấy Rađa ra khỏi rương.";
        if (id == 0 && index == 4) return "Mở menu cây đậu thần rồi chọn Thu hoạch.";
        if (id == 2 && index == 0) return "Đánh quái thường ở đồi của hành tinh và nhặt đủ " + count + " đùi gà rơi ra.";
        if (id == 3 && index == 0) return "Trong bảng Tiềm năng, dùng tiềm năng để tăng một chỉ số gốc.";
        if (id == 3 && index == 1) return "Đến vách núi từ làng, rồi nhặt em bé cạnh vật thể lạ.";
        if (id >= 4 && id <= 6 && index < 3) return "Đi tàu vũ trụ tới hành tinh của mục tiêu và hạ đủ " + count + " con.";
        if (id == 8 && index == 1) return "Đánh đúng loại quái ở bản đồ gợi ý. Bước được tính khi quái làm rơi Ngọc Rồng 7 Sao; hãy nhặt viên ngọc rồi về báo cáo.";
        if (id == 13 && index == 0) return "Tạo hoặc gia nhập bang hội, rồi gặp sư phụ của hành tinh nếu bước chưa cập nhật.";
        if ((id == 14 || id == 15) && index < 3) return "Cần gia nhập bang hội. Hạ quái khi có thêm đồng bang trong cùng khu được tính gấp đôi.";
        if (id == 22 && index == 1) return "Tìm Ca Lích tại Rừng Bamboo, Rừng dương xỉ hoặc Nam Kamê rồi nói chuyện.";
        if (id == 22 && index == 3) return "Quay lại gặp Ca Lích, chọn Đi đến tương lai rồi gặp Bunma trong Nhà Bunma.";
        if (id == 23 && index == 0) return "Bước này được tính khi vào Thành phố phía nam (map 93).";
        if (id == 23 && (index == 1 || index == 2)) return "Theo dõi boss tại Thành phố phía nam, Đảo Balê hoặc Cao nguyên.";
        if (id == 25 && index >= 1 && index <= 3) return "Theo dõi boss tại Thành phố, Ngọn núi hoặc Thung lũng phía bắc.";
        if (id == 27 && index == 0) return "Gặp Thần Mèo ở Tháp Karin để hoàn thành bước này. Server cũng tính khi thao tác nâng sức đánh và đạt ít nhất 35.000 sức đánh gốc.";
        if (id == 27 && index == 1) return "Sử dụng Máy dò Capsule kì bí, đánh Xên con ở tương lai và nhặt đủ " + count + " capsule rơi từ quái.";
        if (id == 27 && index == 4) return "Tiêu diệt dạng thứ hai của Siêu Bọ Hung tại Võ đài Xên bọ hung.";
        if (id == 28 && index == 0) return "Gặp Ôsin tại Đại hội võ thuật. Cổng phó bản Mabư mở lúc " + MajinBuuService.HOUR_OPEN_MAP_MABU + "h theo giờ server.";
        if (id == 28 && index >= 1 && index <= 6) return "Trong phó bản Mabư buổi trưa, hạ mục tiêu đủ " + count + " lần.";
        if (id == 28 && index == 7) return "Gặp lại Ôsin để báo cáo sau khi diệt Mabư.";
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
