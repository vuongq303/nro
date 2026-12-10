package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import nro.models.item.Item;
import nro.models.npc.MagicTree;
import nro.models.player.Player;
import nro.models.player_system.Template;
import nro.models.server.Manager;
import nro.models.services.ItemService;
import nro.models.shop.ItemShop;
import nro.models.shop.Shop;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AdminItems {

    private AdminItems() {
    }

    public static Grant plan(Player live, String storedBag, int itemId, int quantity, String options) {
        if (!hasTemplate(itemId)) {
            throw new IllegalArgumentException("Mã vật phẩm không hợp lệ.");
        }
        if (quantity < 1 || quantity > 100) {
            throw new IllegalArgumentException("Số lượng vật phẩm phải từ 1 đến 100.");
        }

        Template.ItemTemplate template = ItemService.gI().getTemplate(itemId);
        List<Item.ItemOption> itemOptions = getOptions(itemId, options);
        JsonArray bag = live == null ? parseArray(storedBag) : serializeBag(live);
        int slotsNeeded = template.isUpToUp ? 1 : quantity;
        Map<Integer, Item> slots = new LinkedHashMap<>();
        for (int index = 0; index < bag.size() && slots.size() < slotsNeeded; index++) {
            if (!isEmptySlot(bag.get(index))) {
                continue;
            }
            Item item = ItemService.gI().createNewItem((short) itemId, template.isUpToUp ? quantity : 1);
            for (Item.ItemOption option : itemOptions) {
                item.itemOptions.add(new Item.ItemOption(option));
            }
            item.info = item.getInfo();
            slots.put(index, item);
            bag.set(index, new JsonPrimitive(serializeItem(item)));
        }
        if (slots.size() != slotsNeeded) {
            throw new IllegalArgumentException("Hành trang không đủ ô trống để cấp vật phẩm.");
        }
        return new Grant(bag.toString(), Map.copyOf(slots));
    }

    public record Grant(String serializedBag, Map<Integer, Item> slots) {
        public void apply(Player live) {
            slots.forEach((index, item) -> live.inventory.itemsBag.set(index, item));
        }
    }

    static JsonArray previewOptions(int itemId) {
        JsonArray preview = new JsonArray();
        if (!hasTemplate(itemId)) {
            return preview;
        }
        List<Item.ItemOption> options;
        try {
            options = getOptions(itemId, null);
        } catch (IllegalArgumentException unavailableTemplate) {
            // A catalog row can still be browsed when its option templates have not loaded.
            return preview;
        }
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

    private static List<Item.ItemOption> getOptions(int itemId, String options) {
        if (options == null || options.isBlank()) {
            for (Shop shop : Manager.SHOPS) {
                ItemShop item = shop.getItemShop(itemId);
                if (item != null && !item.options.isEmpty()) {
                    return item.options;
                }
            }
            for (int tier = 0; tier < MagicTree.PEA_TEMP.length; tier++) {
                if (MagicTree.PEA_TEMP[tier] == itemId) {
                    return List.of(createOption(tier > 1 ? 2 : 48, MagicTree.PEA_PARAM[tier]));
                }
            }
            List<Item.ItemOption> divineEquipment = ItemService.gI().getBaseDivineEquipmentOptions(itemId);
            if (!divineEquipment.isEmpty()) {
                return divineEquipment;
            }
            return List.of(createOption(73, 0));
        }

        String[] pairs = options.strip().split("\\s+");
        if (pairs.length > 255) {
            throw new IllegalArgumentException("Vật phẩm có quá nhiều chỉ số.");
        }
        List<Item.ItemOption> result = new ArrayList<>();
        for (String pair : pairs) {
            String[] fields = pair.split(":", -1);
            if (fields.length != 2) {
                throw new IllegalArgumentException("Nhập chỉ số theo dạng 47:800 21:15.");
            }
            try {
                result.add(createOption(Integer.parseInt(fields[0]), Integer.parseInt(fields[1])));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Mã và giá trị chỉ số phải là số nguyên.", e);
            }
        }
        return result;
    }

    private static Item.ItemOption createOption(int id, int value) {
        if (id < 0 || id > 255 || id >= Manager.ITEM_OPTION_TEMPLATES.size()
                || Manager.ITEM_OPTION_TEMPLATES.get(id).id != id) {
            throw new IllegalArgumentException("Mã chỉ số vật phẩm không hợp lệ: " + id);
        }
        if (value < 0 || value > 65535) {
            throw new IllegalArgumentException("Giá trị chỉ số vật phẩm phải từ 0 đến 65535.");
        }
        return new Item.ItemOption(id, value);
    }

    private static JsonArray serializeBag(Player live) {
        JsonArray bag = new JsonArray();
        for (Item item : live.inventory.itemsBag) {
            if (item == null) {
                throw new IllegalArgumentException("Hành trang chứa ô dữ liệu không hợp lệ.");
            }
            bag.add(serializeItem(item));
        }
        return bag;
    }

    private static String serializeItem(Item item) {
        boolean occupied = item.isNotNullItem();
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
        entry.add(item.createTime);
        return entry.toString();
    }

    private static boolean isEmptySlot(JsonElement slot) {
        JsonArray entry = slot.isJsonPrimitive() && slot.getAsJsonPrimitive().isString()
                ? parseArray(slot.getAsString()) : asArray(slot);
        if (entry.size() == 0 || !entry.get(0).isJsonPrimitive()) {
            throw new IllegalArgumentException("Hành trang chứa mã vật phẩm không hợp lệ.");
        }
        try {
            return Short.parseShort(entry.get(0).getAsString()) == -1;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Hành trang chứa mã vật phẩm không hợp lệ.", e);
        }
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
