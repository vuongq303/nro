package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import nro.models.managers.GiftCodeManager;
import nro.models.player_system.GiftCode;
import nro.models.player_system.GiftCode.Reward;
import nro.models.player_system.Template.ItemTemplate;
import nro.models.utils.Logger;

final class AdminEvents {
    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Za-z0-9_-]{3,32}");
    // The existing giftcode.expired column uses MySQL TIMESTAMP.
    private static final long MAX_GIFTCODE_EXPIRY = 2_147_483_646_000L;
    private static final int MAX_REWARD_ROWS = 25;
    private static final int MAX_STACK_REWARD = 99_999;

    private AdminEvents() {}

    static void initialize() {
        AdminExpSchedule.initialize();
    }

    static String setManualRate(int rate) {
        return AdminExpSchedule.setManualRate(rate);
    }

    static JsonObject view() throws SQLException {
        JsonObject output = new JsonObject();
        JsonArray codes = new JsonArray();
        long now = System.currentTimeMillis();
        for (GiftCode code : GiftCodeManager.gI().list()) {
            JsonObject entry = new JsonObject();
            boolean unlimited = code.remaining() == GiftCode.UNLIMITED;
            entry.addProperty("id", code.id());
            entry.addProperty("code", code.code());
            entry.addProperty("remaining", unlimited ? -1 : Math.max(0, code.remaining()));
            entry.addProperty("limitUnlimited", unlimited);
            entry.addProperty("createdAt", code.createdAt());
            entry.addProperty("expiresAt", code.expiresAt());
            entry.addProperty("status", code.status(now));
            JsonArray rewards = new JsonArray();
            for (Reward reward : code.rewards()) {
                JsonObject item = new JsonObject();
                item.addProperty("id", reward.id());
                item.addProperty("name", rewardName(reward.id()));
                item.addProperty("quantity", reward.quantity());
                rewards.add(item);
            }
            entry.add("rewards", rewards);
            codes.add(entry);
        }
        output.add("giftcodes", codes);
        output.add("exp", AdminExpSchedule.view());
        return output;
    }

    static JsonObject action(JsonObject input) throws SQLException {
        String action = AdminOperations.string(input, "action", 24);
        boolean expChange = "scheduleExp".equals(action) || "cancelExp".equals(action);
        JsonObject before = expChange ? AdminExpSchedule.view() : null;
        String message = switch (action) {
            case "createGiftcode" -> createGiftcode(input);
            case "stopGiftcode" -> stopGiftcode(input);
            case "scheduleExp" -> {
                int rate = AdminOperations.integer(input, "rate", Byte.MAX_VALUE);
                AdminExpSchedule.set(rate, time(input, "startsAt"), time(input, "endsAt"));
                yield "Đã lưu lịch sự kiện EXP.";
            }
            case "cancelExp" -> {
                AdminExpSchedule.cancel();
                yield "Đã hủy lịch EXP và khôi phục hệ số nền.";
            }
            default -> throw new IllegalArgumentException("Thao tác sự kiện không hợp lệ.");
        };
        Logger.log(Logger.YELLOW, "[Admin web] " + action + "\n");
        JsonObject details = expChange ? AdminExpSchedule.view() : new JsonObject();
        if ("createGiftcode".equals(action)) {
            details.addProperty("code", input.get("code").getAsString());
            details.add("rewards", input.get("rewards"));
            details.add("limit", input.get("limit"));
            details.add("expiresAt", input.get("expiresAt"));
        } else if ("stopGiftcode".equals(action)) {
            details.add("giftcodeId", input.get("id"));
        }
        try {
            AdminAudit.record("events." + action, null, null, null, message, before, details);
        } catch (SQLException e) {
            Logger.logException(AdminEvents.class, e, "Không thể ghi nhật ký sự kiện web.");
        }
        JsonObject output = view();
        output.addProperty("message", message);
        return output;
    }

    private static String createGiftcode(JsonObject input) throws SQLException {
        String code = AdminOperations.string(input, "code", 32).strip();
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException("Giftcode cần 3–32 chữ cái, chữ số, dấu gạch dưới hoặc gạch nối.");
        }
        int limit = AdminOperations.integer(input, "limit", Integer.MAX_VALUE);
        if (limit < 1) {
            throw new IllegalArgumentException("Số lượt đổi phải từ 1 trở lên.");
        }
        long expires = time(input, "expiresAt") / 1000 * 1000;
        if (expires <= System.currentTimeMillis() || expires > MAX_GIFTCODE_EXPIRY) {
            throw new IllegalArgumentException("Hạn dùng phải sau hiện tại và nằm trong giới hạn TIMESTAMP của MySQL.");
        }
        List<Reward> rewards = parseRewards(input.get("rewards"));
        GiftCodeManager.gI().create(code, limit, expires, rewards);
        return "Đã tạo giftcode. Người chơi có thể dùng tại NPC trong game.";
    }

    private static List<Reward> parseRewards(JsonElement value) {
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() == 0
                || value.getAsJsonArray().size() > MAX_REWARD_ROWS) {
            throw new IllegalArgumentException("Chọn từ 1 đến " + MAX_REWARD_ROWS + " dòng phần thưởng.");
        }
        List<Reward> rewards = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        for (JsonElement element : value.getAsJsonArray()) {
            if (!element.isJsonObject() || !element.getAsJsonObject().keySet().equals(Set.of("id", "quantity"))) {
                throw new IllegalArgumentException("Phần thưởng cần mã vật phẩm và số lượng.");
            }
            JsonObject row = element.getAsJsonObject();
            int id = AdminOperations.integer(row, "id", Short.MAX_VALUE);
            int quantity = AdminOperations.integer(row, "quantity", MAX_STACK_REWARD);
            ItemTemplate template = GiftCodeManager.requireItem(id);
            if (!GiftCodeManager.supportsStoredReward(template)) {
                throw new IllegalArgumentException("Vật phẩm " + template.name + " chỉ dùng được trong hoạt động gốc.");
            }
            if (!ids.add(id)) {
                throw new IllegalArgumentException("Mỗi mã vật phẩm chỉ xuất hiện một lần trong giftcode.");
            }
            boolean stack = template.isUpToUp || template.type == 9 || template.type == 10 || template.type == 34;
            if (quantity < 1 || !stack && quantity > 100) {
                throw new IllegalArgumentException("Số lượng cần ít nhất 1, tối đa 100 với vật phẩm không xếp chồng.");
            }
            rewards.add(new Reward(id, quantity, List.of()));
        }
        return rewards;
    }

    private static String stopGiftcode(JsonObject input) throws SQLException {
        int id = AdminOperations.integer(input, "id", Integer.MAX_VALUE);
        if (!GiftCodeManager.gI().stop(id)) {
            throw new IllegalArgumentException("Giftcode không tồn tại hoặc đã dừng.");
        }
        return "Đã dừng giftcode, không thể đổi thêm.";
    }

    private static long time(JsonObject input, String field) {
        try {
            long time = Long.parseLong(AdminOperations.string(input, field, 20));
            if (time < 0 || time > 253_402_300_799_999L) {
                throw new NumberFormatException();
            }
            return time;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Thời điểm không hợp lệ.");
        }
    }

    private static String rewardName(int item) {
        return switch (item) {
            case -1 -> "Vàng";
            case -2 -> "Ngọc xanh";
            case -3 -> "Hồng ngọc";
            default -> {
                try {
                    yield GiftCodeManager.requireItem(item).name;
                } catch (IllegalArgumentException e) {
                    yield "Vật phẩm #" + item;
                }
            }
        };
    }
}
