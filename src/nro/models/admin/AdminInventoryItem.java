package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import nro.models.combine.AdminEquipmentEdit;
import nro.models.consts.ConstItem;
import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.player_system.Template.ItemOptionTemplate;
import nro.models.server.Manager;
import nro.models.services.ItemService;

final class AdminInventoryItem {
    private static final int MAX_OPTION_ID = 255;
    private static final int MAX_OPTION_PARAM = 65_535;
    private static final int MAX_FLAT_HP_KI = MAX_OPTION_PARAM * 1000;
    private static final int PERMANENT_OPTION = 73;
    private static final int EXPIRY_OPTION = 93;
    private static final int ATTACK_PERCENT_OPTION = 50;
    static final int MAX_ATTACK_PERCENT = 100;
    private static final int NORMAL_STACK_LIMIT = 99_999;
    private static final int MATERIAL_STACK_LIMIT = 100_000_000;

    private AdminInventoryItem() {}

    static JsonObject describe(Item item, int slot, String token) {
        boolean occupied = item != null && item.isNotNullItem();
        boolean upgrade = AdminEquipmentEdit.supportsUpgrade(item);
        boolean stars = AdminEquipmentEdit.supportsOpenedStars(item);
        JsonObject description = new JsonObject();
        description.addProperty("slot", slot);
        description.addProperty("id", occupied ? item.template.id : -1);
        description.addProperty("name", occupied ? item.template.name : "");
        description.addProperty("quantity", occupied ? item.quantity : 0);
        description.addProperty("type", occupied ? item.template.type : -1);
        description.addProperty("iconId", occupied ? item.template.iconID : -1);
        description.addProperty("token", token);
        description.addProperty("upgradeLevel", upgrade ? AdminEquipmentEdit.upgradeLevel(item) : 0);
        description.addProperty("openedStars", stars ? AdminEquipmentEdit.openedStars(item) : 0);
        description.addProperty("filledStars", stars ? AdminEquipmentEdit.filledStars(item) : 0);
        description.addProperty("minimumOpenedStars", stars ? AdminEquipmentEdit.minimumOpenedStars(item) : 0);
        description.addProperty("maxUpgradeLevel", upgrade ? AdminEquipmentEdit.maxUpgradeLevel() : 0);
        description.addProperty("maxOpenedStars", stars ? AdminEquipmentEdit.maxOpenedStars() : 0);
        description.addProperty("activationId", occupied && AdminEquipmentEdit.supportsActivation(item)
                ? AdminEquipmentEdit.activationId(item) : 0);
        if (occupied) {
            Instant timestamp = Instant.ofEpochMilli(item.createTime);
            description.addProperty("itemTimestamp", timestamp.toString());
            description.add("expiry", describeExpiry(item, timestamp));
        }

        JsonArray options = new JsonArray();
        if (occupied && item.itemOptions != null) {
            for (ItemOption option : item.itemOptions) {
                if (option == null || option.optionTemplate == null) {
                    continue;
                }
                JsonObject entry = new JsonObject();
                int id = option.optionTemplate.id;
                entry.addProperty("id", id);
                entry.addProperty("param", option.param);
                entry.addProperty("name", option.optionTemplate.name);
                entry.addProperty("editable", isEditable(item, id));
                options.add(entry);
            }
        }
        description.add("options", options);

        JsonArray sets = new JsonArray();
        for (AdminEquipmentEdit.ActivationSet set : AdminEquipmentEdit.supportedSets(item)) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", set.id());
            entry.addProperty("name", set.name());
            sets.add(entry);
        }
        description.add("activationSets", sets);
        return description;
    }

    private static JsonObject describeExpiry(Item item, Instant timestamp) {
        ItemOption expiry = item.itemOptions == null ? null : item.itemOptions.stream()
                .filter(AdminInventoryItem::isExpiry).findFirst().orElse(null);
        JsonObject description = new JsonObject();
        description.addProperty("timed", expiry != null);
        description.addProperty("maxDays", MAX_OPTION_PARAM);
        if (expiry == null) {
            description.add("remainingDays", JsonNull.INSTANCE);
            description.add("expiresAt", JsonNull.INSTANCE);
        } else {
            Instant now = Instant.now();
            Duration age = Duration.between(timestamp, now).abs();
            long elapsedDays = age.toDays();
            description.addProperty("remainingDays", Math.max(0L, expiry.param - elapsedDays));
            description.addProperty("expiresAt", now.minus(age).plus(expiry.param, ChronoUnit.DAYS).toString());
        }
        return description;
    }

    private static boolean isExpiry(ItemOption option) {
        return option != null && option.optionTemplate != null && option.optionTemplate.id == EXPIRY_OPTION;
    }

    private static void changeExpiry(Item item, int days) {
        ItemOption current = item.getOptionById(EXPIRY_OPTION);
        if (days == 0) {
            item.itemOptions.removeIf(AdminInventoryItem::isExpiry);
            if (item.itemOptions.stream().allMatch(option -> option.optionTemplate.id == PERMANENT_OPTION)
                    && item.itemOptions.stream().noneMatch(option -> option.param == 0)
                    && (current != null || ItemService.gI().getDefaultItemOptions(item.template).stream()
                    .anyMatch(AdminInventoryItem::isExpiry))) {
                ItemOptionTemplate permanent = configuredOption(PERMANENT_OPTION);
                if (permanent == null) {
                    throw new IllegalArgumentException("Máy chủ chưa cấu hình chỉ số vật phẩm vĩnh viễn.");
                }
                item.itemOptions.add(new ItemOption(permanent, 0));
            }
            return;
        }
        if (current == null) {
            ItemOptionTemplate expiry = configuredOption(EXPIRY_OPTION);
            if (expiry == null) {
                throw new IllegalArgumentException("Máy chủ chưa cấu hình chỉ số hạn dùng.");
            }
            item.itemOptions.add(new ItemOption(expiry, days));
        } else {
            item.itemOptions.removeIf(option -> option != current && isExpiry(option));
            current.param = days;
        }
        item.createTime = System.currentTimeMillis();
    }

    static Item change(Item item, String action, JsonObject input, boolean equipped) {
        if (item == null || !item.isNotNullItem()) {
            throw new IllegalArgumentException("Ô này không có vật phẩm.");
        }
        ItemService items = ItemService.gI();
        if ("delete".equals(action)) {
            return items.createItemNull();
        }
        boolean update = "update".equals(action);
        boolean equipment = "equipment".equals(action);
        if (!update && !equipment) {
            throw new IllegalArgumentException("Thao tác vật phẩm không hợp lệ.");
        }

        Integer quantity = update ? optional(input, "quantity", maxQuantity(item, equipped)) : null;
        Integer expiryDays = update ? optional(input, "expiryDays", MAX_OPTION_PARAM) : null;
        Integer upgradeLevel = equipment ? optional(input, "upgradeLevel", AdminEquipmentEdit.maxUpgradeLevel()) : null;
        Integer openedStars = equipment ? optional(input, "openedStars", AdminEquipmentEdit.maxOpenedStars()) : null;
        Integer activationId = equipment ? optional(input, "activationId", MAX_OPTION_ID) : null;
        Integer attackPercent = equipment ? optional(input, "attackPercent", MAX_ATTACK_PERCENT) : null;
        boolean replaceOptions = update && input.has("options");
        boolean editEquipment = upgradeLevel != null || openedStars != null || activationId != null;
        if (quantity == null && expiryDays == null && !replaceOptions && !editEquipment && attackPercent == null) {
            throw new IllegalArgumentException("Hãy nhập ít nhất một thay đổi cho vật phẩm.");
        }
        if (quantity != null && quantity < 1) {
            throw new IllegalArgumentException("Số lượng vật phẩm phải từ 1 trở lên.");
        }
        if (item.itemOptions == null || item.itemOptions.stream().anyMatch(option -> option == null
                || option.optionTemplate == null)) {
            throw new IllegalArgumentException("Vật phẩm có dòng chỉ số không hợp lệ.");
        }

        Item updated = items.copyItem(item);
        updated.quantityGD = item.quantityGD;
        updated.id = item.id;
        updated.text = item.text;
        updated.expire = item.expire;
        if (quantity != null) {
            updated.quantity = quantity;
        }
        if (replaceOptions) {
            replaceEditable(updated, readOptions(item, input.get("options")));
            validateWoodChest(updated);
            restoreDefaults(items, updated, expiryDays != null);
        }
        if (expiryDays != null) {
            changeExpiry(updated, expiryDays);
        }
        if (editEquipment) {
            AdminEquipmentEdit.apply(updated, upgradeLevel, openedStars, activationId);
        }
        if (attackPercent != null) {
            ItemOptionTemplate template = configuredOption(ATTACK_PERCENT_OPTION);
            if (attackPercent < 1 || template == null || !AdminEquipmentEdit.supportsUpgrade(updated)) {
                throw new IllegalArgumentException("Chỉ có thể thêm 1–100% sức đánh cho áo, quần, găng, giày và nhẫn/rađa.");
            }
            boolean exists = updated.itemOptions.stream().anyMatch(option -> option.optionTemplate.id == ATTACK_PERCENT_OPTION
                    && option.param == attackPercent);
            if (!exists) {
                updated.itemOptions.add(new ItemOption(template, attackPercent));
            }
        }
        validateOptionCount(updated.itemOptions.size());
        updated.options = item.options == item.itemOptions ? updated.itemOptions : item.options;
        updated.info = updated.getInfo();
        return updated;
    }

    private static int maxQuantity(Item item, boolean equipped) {
        if (equipped || !item.template.isUpToUp) {
            return 1;
        }
        int id = item.template.id;
        if (item.template.type == 14 || id >= 1066 && id <= 1070 || id == 457 || id == 610
                || id == 2048 || id >= 2050 && id <= 2055 || id == 821 || id == 2075) {
            return MATERIAL_STACK_LIMIT;
        }
        return NORMAL_STACK_LIMIT;
    }

    private static Integer optional(JsonObject input, String key, int max) {
        return input.has(key) ? AdminOperations.integer(input, key, max) : null;
    }

    private static boolean isEditable(Item item, int id) {
        return !isManaged(item, id) && configuredOption(id) != null;
    }

    private static boolean isManaged(Item item, int id) {
        return id == EXPIRY_OPTION || AdminEquipmentEdit.isActivationOption(id)
                || (id == 72 || id == 209) && AdminEquipmentEdit.supportsUpgrade(item)
                || (id == 102 || id == 107 || id == 218 || id == 228) && AdminEquipmentEdit.supportsOpenedStars(item);
    }

    private static ItemOptionTemplate configuredOption(int id) {
        if (id < 0 || id > MAX_OPTION_ID || id >= Manager.ITEM_OPTION_TEMPLATES.size()) {
            return null;
        }
        ItemOptionTemplate template = ItemService.gI().getItemOptionTemplate(id);
        return template != null && template.id == id ? template : null;
    }

    private static List<ItemOption> readOptions(Item item, JsonElement values) {
        if (values == null || !values.isJsonArray()) {
            throw new IllegalArgumentException("Danh sách chỉ số phải có dạng mảng.");
        }
        JsonArray rows = values.getAsJsonArray();
        validateOptionCount(rows.size());
        Map<OptionValue, Integer> legacyValues = new HashMap<>();
        for (ItemOption existing : item.itemOptions) {
            int id = existing.optionTemplate.id;
            if ((existing.param < 0 || existing.param > maxOptionParam(id)) && isEditable(item, id)) {
                legacyValues.merge(new OptionValue(id, existing.param), 1, Integer::sum);
            }
        }
        List<ItemOption> options = new ArrayList<>(rows.size());
        for (JsonElement row : rows) {
            if (!row.isJsonObject()) {
                throw new IllegalArgumentException("Mỗi chỉ số cần có mã và giá trị.");
            }
            JsonObject input = row.getAsJsonObject();
            int id = AdminOperations.integer(input, "id", MAX_OPTION_ID);
            ItemOptionTemplate template = configuredOption(id);
            if (template == null) {
                throw new IllegalArgumentException("Chỉ số " + id + " chưa được máy chủ cấu hình.");
            }
            if (isManaged(item, id)) {
                throw new IllegalArgumentException("Chỉ số " + id + " do hệ thống quản lý.");
            }
            int value = optionParam(input);
            int maxValue = maxOptionParam(id);
            if (value < 0 || value > maxValue) {
                OptionValue key = new OptionValue(id, value);
                Integer count = legacyValues.get(key);
                if (count == null || count == 0) {
                    throw new IllegalArgumentException("Giá trị mới cho chỉ số " + id + " phải từ 0 đến " + maxValue + ".");
                }
                legacyValues.put(key, count - 1);
            }
            options.add(new ItemOption(template, value));
        }
        return options;
    }

    private static int maxOptionParam(int id) {
        return id == 6 || id == 7 ? MAX_FLAT_HP_KI : MAX_OPTION_PARAM;
    }

    private static int optionParam(JsonObject input) {
        try {
            return Integer.parseInt(AdminOperations.string(input, "param", 20).strip());
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Giá trị chỉ số phải là số nguyên.");
        }
    }

    private static void replaceEditable(Item item, List<ItemOption> replacements) {
        List<ItemOption> merged = new ArrayList<>();
        int next = 0;
        for (ItemOption original : item.itemOptions) {
            if (!isEditable(item, original.optionTemplate.id)) {
                merged.add(original);
            } else if (next < replacements.size()) {
                merged.add(replacements.get(next++));
            }
        }
        merged.addAll(replacements.subList(next, replacements.size()));
        item.itemOptions = merged;
    }

    private static void validateWoodChest(Item item) {
        if (item.template.id != ConstItem.RUONG_GO) {
            return;
        }
        ItemOption level = null;
        for (ItemOption option : item.itemOptions) {
            if (option.optionTemplate.id == ConstItem.WOOD_CHEST_LEVEL_OPTION) {
                if (level != null || option.param < 0 || option.param > ConstItem.MAX_WOOD_CHEST_LEVEL) {
                    throw new IllegalArgumentException("Rương Gỗ chỉ nhận một chỉ số cấp (72) từ 0 đến "
                            + ConstItem.MAX_WOOD_CHEST_LEVEL + ".");
                }
                level = option;
            }
        }
    }

    private static void restoreDefaults(ItemService items, Item updated, boolean replaceExpiry) {
        int quantity = updated.quantity;
        boolean hadExpiry = updated.getOptionById(EXPIRY_OPTION) != null;
        items.restoreMissingItemOptions(updated);
        if (updated.quantity != quantity) {
            throw new IllegalArgumentException("Hãy giữ lại chỉ số tích lũy của vật phẩm đang xếp chồng.");
        }
        if (!replaceExpiry && !hadExpiry && updated.getOptionById(EXPIRY_OPTION) != null) {
            throw new IllegalArgumentException("Hãy giữ ít nhất một chỉ số để giữ nguyên hạn dùng của vật phẩm.");
        }
    }

    private static void validateOptionCount(int size) {
        if (size > Byte.MAX_VALUE) {
            throw new IllegalArgumentException("Vật phẩm có quá nhiều dòng chỉ số.");
        }
    }

    private record OptionValue(int id, int param) {}
}
