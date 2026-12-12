package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import nro.models.combine.AdminEquipmentEdit;
import nro.models.consts.ConstItem;
import nro.models.item.Item;
import nro.models.player.Player;
import nro.models.player_system.Template;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AdminItems {

    private static final int MAX_CLIENT_ITEM_OPTIONS = Byte.MAX_VALUE;

    private AdminItems() {
    }

    public static Grant plan(Player live, String storedBag, int itemId, int quantity, String options) {
        return plan(live, storedBag, itemId, quantity, legacyOptions(options), "", live == null ? 0 : live.gender);
    }

    static Grant plan(Player live, String storedBag, int itemId, int quantity, List<Item.ItemOption> overrides, String source,
                      int gender) {
        Template.ItemTemplate template = requireTemplate(itemId);
        if (quantity < 1 || quantity > 100) {
            throw new IllegalArgumentException("Số lượng vật phẩm phải từ 1 đến 100.");
        }

        AdminItemSources.Variant variant = AdminItemSources.choose(AdminItemSources.forItem(template), source);
        ItemService.TemplateDefaults defaults = ItemService.templateDefaults(template.id);
        if (defaults.activationId() != null && overrides.stream()
                .anyMatch(option -> AdminEquipmentEdit.isActivationOption(option.optionTemplate.id))) {
            throw new IllegalArgumentException("Mẫu vật phẩm đã quy định bộ kích hoạt. Chỉnh bộ của từng món trong kho người chơi.");
        }
        JsonArray bag = live == null ? parseArray(storedBag) : encodeItems(live.inventory.itemsBag);
        List<Item> workingBag = new ArrayList<>(bag.size());
        List<String> before = new ArrayList<>(bag.size());
        for (int index = 0; index < bag.size(); index++) {
            Item item = live == null ? readStoredItem(bag.get(index))
                    : copySlot(live.inventory.itemsBag.get(index));
            workingBag.add(item);
            before.add(serializeItem(item));
        }

        for (int count = 0; count < quantity; count++) {
            Item item = ItemService.gI().createNewItem(template.id);
            List<Item.ItemOption> nativeOptions = ItemService.gI().applyTemplateDefaults(
                    template, variant.options().apply(gender), defaults);
            item.templateDefaultsPending = false;
            applyOptions(item, nativeOptions, overrides);
            ItemService.gI().repairActivationPair(item);
            if (itemId == ConstItem.RUONG_GO) {
                completeWoodChestOptions(item.itemOptions);
            }
            validateOptionCount(item.itemOptions.size());
            if (!InventoryService.gI().addItemList(workingBag, item)) {
                throw new IllegalArgumentException("Hành trang không đủ chỗ để cấp toàn bộ vật phẩm.");
            }
        }

        Map<Integer, Item> slots = new LinkedHashMap<>();
        for (int index = 0; index < workingBag.size(); index++) {
            Item item = workingBag.get(index);
            String serialized = serializeItem(item);
            if (!serialized.equals(before.get(index))) {
                for (Item.ItemOption option : item.itemOptions) {
                    int optionId = option.optionTemplate.id;
                    if ((optionId == 1 || optionId == 31) && option.param > 65_535) {
                        throw new IllegalArgumentException("Chỉ số tích lũy vượt giới hạn 65.535 của client.");
                    }
                }
                item.info = item.getInfo();
                slots.put(index, item);
                bag.set(index, new JsonPrimitive(serialized));
            }
        }
        return new Grant(bag.toString(), Map.copyOf(slots));
    }

    public record Grant(String serializedBag, Map<Integer, Item> slots) {
        public void apply(Player live) {
            List<Item> bag = live.inventory.itemsBag;
            slots.forEach((index, item) -> {
                Item existing = bag.get(index);
                if (existing != null && existing.isNotNullItem() && existing.template.id == item.template.id) {
                    existing.quantity = item.quantity;
                    existing.itemOptions = item.itemOptions;
                    existing.info = item.info;
                } else {
                    bag.set(index, item);
                }
            });
        }
    }

    static JsonArray previewVariants(int itemId) {
        JsonArray variants = new JsonArray();
        if (!hasTemplate(itemId)) {
            return variants;
        }
        for (AdminItemSources.Variant variant : AdminItemSources.forItem(requireTemplate(itemId))) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", variant.id());
            entry.addProperty("label", variant.label());
            entry.add("options", describeOptions(ItemService.gI().applyTemplateDefaults(itemId, variant.preview())));
            if (variant.detail() != null) {
                entry.addProperty("detail", variant.detail());
            }
            variants.add(entry);
        }
        return variants;
    }

    private static JsonArray describeOptions(List<Item.ItemOption> options) {
        JsonArray preview = new JsonArray();
        for (Item.ItemOption option : options) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", option.optionTemplate.id);
            entry.addProperty("param", option.param);
            entry.addProperty("label", option.getOptionString());
            preview.add(entry);
        }
        return preview;
    }

    private static boolean hasTemplate(int itemId) {
        return itemId >= 0 && itemId <= Short.MAX_VALUE && itemId < Manager.ITEM_TEMPLATES.size()
                && Manager.ITEM_TEMPLATES.get(itemId).id == itemId;
    }

    static Template.ItemTemplate requireTemplate(int itemId) {
        if (!hasTemplate(itemId)) {
            throw new IllegalArgumentException("Mã vật phẩm không hợp lệ.");
        }
        return ItemService.gI().getTemplate(itemId);
    }

    static List<Item.ItemOption> giftOptions(Template.ItemTemplate item, JsonElement input) {
        if (input == null) return List.of();
        if (input.isJsonPrimitive()) return legacyOptions(input.getAsString());
        if (!input.isJsonArray()) {
            throw new IllegalArgumentException("Chỉ số tặng cần là danh sách hoặc chuỗi mã và giá trị.");
        }
        JsonArray rows = input.getAsJsonArray();
        validateOptionCount(rows.size());
        List<Item.ItemOption> options = new ArrayList<>(rows.size());
        for (JsonElement row : rows) {
            if (!row.isJsonObject() || !row.getAsJsonObject().keySet().equals(Set.of("id", "param"))) {
                throw new IllegalArgumentException("Mỗi chỉ số cần đúng mã id và giá trị param.");
            }
            JsonObject value = row.getAsJsonObject();
            int id = AdminOperations.integer(value, "id", AdminItemOptions.MAX_ID);
            if (!AdminItemOptions.allowsGift(item, id)) {
                throw new IllegalArgumentException("Chỉ số " + id + " do cơ chế vật phẩm quản lý hoặc chưa có dữ liệu.");
            }
            int param = AdminOperations.integer(value, "param", AdminItemOptions.inventoryMax(item, id));
            options.add(new Item.ItemOption(AdminItemOptions.configured(id), param));
        }
        return options;
    }

    private static List<Item.ItemOption> legacyOptions(String options) {
        if (options == null || options.isBlank()) {
            return List.of();
        }
        if (options.length() > 400) {
            throw new IllegalArgumentException("Danh sách chỉ số tùy chỉnh quá dài.");
        }

        String[] pairs = options.strip().split("\\s+");
        validateOptionCount(pairs.length);
        List<Item.ItemOption> result = new ArrayList<>(pairs.length);
        Set<Integer> ids = new HashSet<>();
        for (String pair : pairs) {
            String[] fields = pair.split(":", -1);
            if (fields.length != 2) {
                throw new IllegalArgumentException("Nhập chỉ số theo dạng 47:800 21:15.");
            }
            try {
                int id = Integer.parseInt(fields[0]);
                Item.ItemOption option = createOption(id, Integer.parseInt(fields[1]));
                if (!ids.add(id)) {
                    throw new IllegalArgumentException("Mỗi mã chỉ số tùy chỉnh chỉ được nhập một lần.");
                }
                result.add(option);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Mã và giá trị chỉ số phải là số nguyên.", e);
            }
        }
        return result;
    }

    private static void applyOptions(Item item, List<Item.ItemOption> nativeOptions,
                                     List<Item.ItemOption> overrides) {
        Map<Integer, Deque<Item.ItemOption>> remaining = new HashMap<>();
        for (Item.ItemOption option : overrides) {
            remaining.computeIfAbsent(option.optionTemplate.id, id -> new ArrayDeque<>()).addLast(option);
        }
        for (Item.ItemOption nativeOption : nativeOptions) {
            int id = nativeOption.optionTemplate.id;
            Deque<Item.ItemOption> replacements = remaining.get(id);
            if (replacements == null) {
                item.itemOptions.add(new Item.ItemOption(nativeOption));
            } else if (!replacements.isEmpty()) {
                item.itemOptions.add(new Item.ItemOption(replacements.removeFirst()));
            }
        }
        for (Item.ItemOption option : overrides) {
            Deque<Item.ItemOption> replacements = remaining.get(option.optionTemplate.id);
            if (replacements.peekFirst() == option) {
                item.itemOptions.add(new Item.ItemOption(replacements.removeFirst()));
            }
        }
    }

    private static void completeWoodChestOptions(List<Item.ItemOption> options) {
        List<Item.ItemOption> levels = options.stream()
                .filter(option -> option.optionTemplate.id == ConstItem.WOOD_CHEST_LEVEL_OPTION).toList();
        if (levels.size() > 1 || (!levels.isEmpty() && levels.get(0).param > ConstItem.MAX_WOOD_CHEST_LEVEL)) {
            throw new IllegalArgumentException("Rương Gỗ chỉ nhận một chỉ số cấp (72) với giá trị từ 0 đến 12.");
        }
        if (levels.isEmpty()) {
            options.add(createOption(ConstItem.WOOD_CHEST_LEVEL_OPTION, ConstItem.DEFAULT_GIFT_WOOD_CHEST_LEVEL));
        }
        if (options.stream().noneMatch(option -> option.optionTemplate.id == 30)) {
            options.add(createOption(30, 0));
        }
        validateOptionCount(options.size());
    }

    static String useNote(int itemId) {
        return switch (itemId) {
            case ConstItem.RUONG_GO -> "Rương tặng mặc định cấp 1. Có thể chọn cấp bằng chỉ số 72 từ 0 đến 12. "
                    + "Nếu vừa nhận thưởng ở Võ Đài hôm nay, cần chờ sang ngày mới để mở.";
            case ConstItem.RUONG_BAC -> "Dùng bảng phần thưởng Võ Đài cấp 6.";
            case ConstItem.RUONG_VANG -> "Dùng bảng phần thưởng Võ Đài cấp 12.";
            case ConstItem.RUONG_TRANH_NGOC_NAMEC -> "Mở ra một viên Ngọc Rồng 3 sao.";
            case 1173 -> "Mở ra một mảnh trang bị Thiên Sứ ngẫu nhiên.";
            case 1397, 1398, 1399, 1400, 1401, 1402 -> "Chọn cấp khi mở để nhận trang bị đúng loại.";
            case 1403 -> "Mở ra một sách kỹ năng ngẫu nhiên cho nhân vật.";
            case 1440 -> "Mở ra một Sao Pha Lê màu ngẫu nhiên.";
            case 1453 -> "Mở ra một Sao Pha Lê màu cấp 2 ngẫu nhiên.";
            case 1671 -> "Mở ra một loại nước mía sự kiện mùa hè ngẫu nhiên.";
            case 1560 -> "Cần Chìa khóa vàng (1561) và một ô trống trong hành trang.";
            case 1537, 1569, 1775 -> "Cần một ô trống trong hành trang để nhận thưởng.";
            case 1795 -> "Cần tích đủ 3.000 sức mạnh Kilis và có đệ Mabư đạt 40 tỷ sức mạnh để mở.";
            default -> null;
        };
    }

    private static void validateOptionCount(int count) {
        if (count > MAX_CLIENT_ITEM_OPTIONS) {
            throw new IllegalArgumentException("Vật phẩm có quá nhiều chỉ số.");
        }
    }

    private static Item.ItemOption createOption(int id, int value) {
        var template = AdminItemOptions.configured(id);
        if (template == null) {
            throw new IllegalArgumentException("Mã chỉ số vật phẩm không hợp lệ: " + id);
        }
        if (value < 0 || value > 65535) {
            throw new IllegalArgumentException("Giá trị chỉ số vật phẩm phải từ 0 đến 65535.");
        }
        return new Item.ItemOption(template, value);
    }

    static String serializeItems(List<Item> items) {
        return encodeItems(items).toString();
    }

    private static JsonArray encodeItems(List<Item> items) {
        JsonArray bag = new JsonArray();
        for (Item item : items) {
            bag.add(serializeItem(item));
        }
        return bag;
    }

    private static Item copySlot(Item item) {
        return item == null ? ItemService.gI().createItemNull() : ItemService.gI().copyItem(item);
    }

    static String serializeItem(Item item) {
        boolean occupied = item != null && item.isNotNullItem();
        JsonArray entry = new JsonArray();
        entry.add(occupied ? item.template.id : -1);
        entry.add(occupied ? item.quantity : 0);
        JsonArray options = new JsonArray();
        if (occupied) {
            for (Item.ItemOption option : item.itemOptions) {
                JsonArray values = new JsonArray();
                values.add(option.optionTemplate.id);
                values.add(option.param);
                options.add(values.toString());
            }
        }
        entry.add(options.toString());
        entry.add(item == null ? 0L : item.createTime);
        return entry.toString();
    }

    private static Item readStoredItem(JsonElement slot) {
        return readStoredItem(slot, true);
    }

    static Item readStoredItem(JsonElement slot, boolean restoreOptions) {
        try {
            JsonArray entry = asItemArray(slot);
            int itemId = Integer.parseInt(entry.get(0).getAsString());
            ItemService items = ItemService.gI();
            if (itemId == -1) {
                return items.createItemNull();
            }
            Template.ItemTemplate template = requireTemplate(itemId);
            Item item = items.createStoredItem(template.id, Integer.parseInt(entry.get(1).getAsString()));
            for (JsonElement option : asItemArray(entry.get(2))) {
                JsonArray pair = asItemArray(option);
                int optionId = Integer.parseInt(pair.get(0).getAsString());
                int param = Integer.parseInt(pair.get(1).getAsString());
                item.itemOptions.add(new Item.ItemOption(optionId, param));
            }
            item.createTime = Long.parseLong(entry.get(3).getAsString());
            if (restoreOptions) {
                if (items.isOutOfDateTime(item)) {
                    return items.createItemNull();
                }
                items.restoreMissingItemOptions(item);
            }
            return item;
        } catch (IllegalStateException | IndexOutOfBoundsException | NumberFormatException e) {
            throw new IllegalArgumentException("Hành trang chứa dữ liệu vật phẩm không hợp lệ.", e);
        }
    }

    private static JsonArray asItemArray(JsonElement value) {
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? parseArray(value.getAsString()) : asArray(value);
    }

    private static JsonArray parseArray(String json) {
        if (json == null) {
            throw new IllegalArgumentException("Hành trang chưa có dữ liệu.");
        }
        try {
            return asArray(new JsonParser().parse(json));
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Dữ liệu hành trang không hợp lệ.", e);
        }
    }

    private static JsonArray asArray(JsonElement elements) {
        if (!elements.isJsonArray()) {
            throw new IllegalArgumentException("Dữ liệu hành trang không hợp lệ.");
        }
        return elements.getAsJsonArray();
    }
}
