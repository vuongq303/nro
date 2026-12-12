package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import nro.models.combine.AdminEquipmentEdit;
import nro.models.consts.ConstItem;
import nro.models.item.Item;
import nro.models.player_system.Template.ItemOptionTemplate;
import nro.models.player_system.Template.ItemTemplate;
import nro.models.server.Manager;
import nro.models.services.ItemService.TemplateOption;

final class AdminItemOptions {
    static final int MAX_ID = 255;
    static final int MAX_PARAM = 65_535;
    private static final Set<Integer> SYSTEM_DEFAULTS = Set.of(1, 30, 31, 72, 73, 93, 102, 107,
            209, 210, 213, 218, 228, 231, 232, 235, 250);
    private static final Set<Integer> PLACEHOLDERS = Set.of(39, 66, 172);

    private AdminItemOptions() {}

    static JsonObject list(String context, String itemId) {
        ItemTemplate template;
        try {
            if (!itemId.matches("[0-9]{1,5}")) throw new NumberFormatException();
            template = AdminItems.requireTemplate(Integer.parseInt(itemId));
        } catch (NumberFormatException invalid) {
            throw new IllegalArgumentException("Mã vật phẩm không hợp lệ.");
        }
        JsonArray options = switch (context) {
            case "inventory" -> inventory(template);
            case "gift" -> gift(template);
            case "balance" -> balance(List.of());
            default -> throw new IllegalArgumentException("Phạm vi danh mục chỉ số không hợp lệ.");
        };
        JsonObject response = new JsonObject();
        response.add("options", options);
        return response;
    }

    private static JsonArray inventory(ItemTemplate template) {
        Item sample = new Item();
        sample.template = template;
        JsonArray options = new JsonArray();
        for (int id = 0; id < Manager.ITEM_OPTION_TEMPLATES.size() && id <= MAX_ID; id++) {
            ItemOptionTemplate option = configured(id);
            if (hasLabel(option) && AdminInventoryItem.isEditable(sample, id)) {
                options.add(describe(option, inventoryMax(template, id)));
            }
        }
        return options;
    }

    private static JsonArray gift(ItemTemplate template) {
        JsonArray options = new JsonArray();
        if (AdminOperations.isEffectGift(template.id, template.type)
                || AdminOperations.giftRestriction(template.id, template.type) != null) {
            return options;
        }
        for (int id = 0; id < Manager.ITEM_OPTION_TEMPLATES.size() && id <= MAX_ID; id++) {
            ItemOptionTemplate option = configured(id);
            if (hasLabel(option) && allowsGift(template, id)) {
                options.add(describe(option, inventoryMax(template, id)));
            }
        }
        return options;
    }

    static JsonArray balance(List<TemplateOption> stored) {
        JsonArray options = new JsonArray();
        for (int id = 0; id < Manager.ITEM_OPTION_TEMPLATES.size() && id <= MAX_ID; id++) {
            ItemOptionTemplate option = configured(id);
            if (allowsBalance(id) && hasLabel(option)) {
                options.add(describe(option, maxParam(id)));
            }
        }
        stored.stream().map(TemplateOption::id).distinct().forEach(id -> {
            ItemOptionTemplate option = configured(id);
            if (option != null && !hasLabel(option)) {
                JsonObject entry = describe(option, maxParam(id));
                entry.addProperty("selectable", false);
                options.add(entry);
            }
        });
        return options;
    }

    static ItemOptionTemplate configured(int id) {
        if (id < 0 || id > MAX_ID || id >= Manager.ITEM_OPTION_TEMPLATES.size()) return null;
        ItemOptionTemplate option = Manager.ITEM_OPTION_TEMPLATES.get(id);
        return option != null && option.id == id ? option : null;
    }

    static boolean allowsBalance(int id) {
        return configured(id) != null && !SYSTEM_DEFAULTS.contains(id) && !AdminEquipmentEdit.isActivationOption(id);
    }

    static boolean allowsGift(ItemTemplate template, int id) {
        return allowsBalance(id) || configured(id) != null && (isWoodChestLevel(template, id)
                || template.id == 1795 && id == 250);
    }

    static int maxParam(int id) {
        return id == 6 || id == 7 ? MAX_PARAM * 1000 : MAX_PARAM;
    }

    static int inventoryMax(ItemTemplate template, int id) {
        return isWoodChestLevel(template, id) ? ConstItem.MAX_WOOD_CHEST_LEVEL : maxParam(id);
    }

    private static boolean isWoodChestLevel(ItemTemplate template, int id) {
        return template.id == ConstItem.RUONG_GO && id == ConstItem.WOOD_CHEST_LEVEL_OPTION;
    }

    private static boolean hasLabel(ItemOptionTemplate option) {
        return option != null && option.name != null && !option.name.isBlank() && !PLACEHOLDERS.contains(option.id);
    }

    private static JsonObject describe(ItemOptionTemplate option, int maxParam) {
        JsonObject row = new JsonObject();
        row.addProperty("id", option.id);
        row.addProperty("name", option.name);
        row.addProperty("label", hasLabel(option) ? option.name.replace("#", "…").strip() : "Chỉ số cũ " + option.id);
        row.addProperty("minParam", 0);
        row.addProperty("maxParam", maxParam);
        row.addProperty("selectable", true);
        return row;
    }
}
