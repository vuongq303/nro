package nro.models.combine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nro.models.consts.ConstPlayer;
import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.player_system.Template.ItemOptionTemplate;
import nro.models.server.Manager;
import nro.models.services.ItemService;

public final class AdminEquipmentEdit {
    private static final int FILLED_STARS_OPTION = 102;
    private static final int OPENED_STARS_OPTION = 107;
    private static final int STRENGTHENED_SLOT_OPTION = 228;
    private static final int NO_ACTIVATION = 0;
    private static final Map<Integer, Integer> ACTIVATION_BY_OPTION = activationByOption();

    private AdminEquipmentEdit() {}

    public record ActivationSet(int id, String name) {}

    public static boolean supports(Item item) {
        return supportsUpgrade(item) || supportsOpenedStars(item);
    }

    public static boolean supportsUpgrade(Item item) {
        return item != null && item.isNotNullItem() && item.template.type >= 0 && item.template.type < 5;
    }

    public static boolean supportsOpenedStars(Item item) {
        return CombineSystem.isTrangBiPhaLeHoa(item) && item.template.type >= 0;
    }

    public static boolean supportsActivation(Item item) {
        return supportsUpgrade(item);
    }

    public static int maxUpgradeLevel() {
        return CombineService.MAX_LEVEL_ITEM;
    }

    public static int maxOpenedStars() {
        return CombineService.MAX_STAR_ITEM;
    }

    public static int upgradeLevel(Item item) {
        return optionValue(item, NangCapVatPham.UPGRADE_LEVEL_OPTION);
    }

    public static int openedStars(Item item) {
        return optionValue(item, OPENED_STARS_OPTION);
    }

    public static int filledStars(Item item) {
        return optionValue(item, FILLED_STARS_OPTION);
    }

    public static int minimumOpenedStars(Item item) {
        int minimum = 0;
        if (item != null && item.itemOptions != null) {
            for (ItemOption option : item.itemOptions) {
                int id = optionId(option);
                if (id == FILLED_STARS_OPTION || id == STRENGTHENED_SLOT_OPTION) {
                    minimum = Math.max(minimum, option.param);
                }
            }
        }
        return minimum;
    }

    public static int activationId(Item item) {
        if (item != null && item.itemOptions != null) {
            for (ItemOption option : item.itemOptions) {
                Integer set = ACTIVATION_BY_OPTION.get(optionId(option));
                if (set != null) {
                    return set;
                }
            }
        }
        return NO_ACTIVATION;
    }

    public static boolean isActivationOption(int id) {
        return ACTIVATION_BY_OPTION.containsKey(id);
    }

    public static List<ActivationSet> supportedSets(Item item) {
        if (!supportsActivation(item)) {
            return List.of();
        }
        Map<Integer, ActivationSet> sets = new LinkedHashMap<>();
        ItemService items = ItemService.gI();
        for (int planet = ConstPlayer.TRAI_DAT; planet <= ConstPlayer.XAYDA; planet++) {
            if (item.template.gender >= 3 || item.template.gender == planet) {
                for (int setId : items.getActivationSetIdsForPlanet(planet)) {
                    ItemOptionTemplate template = configuredOption(setId);
                    if (template != null) {
                        sets.putIfAbsent(setId, new ActivationSet(setId, template.name));
                    }
                }
            }
        }
        return List.copyOf(sets.values());
    }

    public static void apply(Item item, Integer upgradeLevel, Integer openedStars, Integer activationId) {
        if (!supports(item)) {
            throw new IllegalArgumentException("Vật phẩm này không hỗ trợ chỉnh sửa trang bị.");
        }
        if (upgradeLevel == null && openedStars == null && activationId == null) {
            return;
        }
        if (item.itemOptions == null || item.itemOptions.stream().anyMatch(option -> optionId(option) < 0)) {
            throw new IllegalArgumentException("Trang bị có dòng chỉ số không hợp lệ.");
        }
        Item updated = ItemService.gI().copyItem(item);
        if (upgradeLevel != null) {
            applyUpgrade(updated, upgradeLevel);
        }
        if (openedStars != null) {
            applyOpenedStars(updated, openedStars);
        }
        if (activationId != null) {
            applyActivation(updated, activationId);
        }
        if (updated.itemOptions.size() > Byte.MAX_VALUE) {
            throw new IllegalArgumentException("Trang bị có quá nhiều dòng chỉ số.");
        }
        String info = updated.getInfo();
        item.itemOptions = updated.itemOptions;
        item.info = info;
    }

    private static void applyUpgrade(Item item, int targetLevel) {
        int existingLevel = upgradeLevel(item);
        if (!supportsUpgrade(item) || targetLevel < 0 || targetLevel > maxUpgradeLevel() || existingLevel < 0) {
            throw new IllegalArgumentException("Cấp nâng trang bị phải từ +0 đến +" + maxUpgradeLevel() + ".");
        }
        if (targetLevel < existingLevel) {
            throw new IllegalArgumentException("Không thể hạ cấp nâng mà giữ đúng chỉ số gốc đã làm tròn.");
        }
        if (targetLevel == existingLevel) {
            return;
        }
        NangCapVatPham.UpgradeStats stats = NangCapVatPham.upgradeStats(item, existingLevel);
        for (int level = existingLevel; level < targetLevel; level++) {
            stats.primary().param = NangCapVatPham.increasedStat(stats.primary());
            if (stats.secondary() != null) {
                stats.secondary().param = NangCapVatPham.increasedStat(stats.secondary());
            }
        }
        if (!item.itemOptions.contains(stats.primary())) {
            item.itemOptions.add(stats.primary());
        }
        if (stats.secondary() != null && !item.itemOptions.contains(stats.secondary())) {
            item.itemOptions.add(stats.secondary());
        }
        setOptionValue(item, NangCapVatPham.UPGRADE_LEVEL_OPTION, targetLevel);
    }

    private static void applyOpenedStars(Item item, int targetStars) {
        if (!supportsOpenedStars(item) || targetStars < 0 || targetStars > maxOpenedStars()) {
            throw new IllegalArgumentException("Số lỗ sao phải từ 0 đến " + maxOpenedStars() + ".");
        }
        int minimum = minimumOpenedStars(item);
        if (targetStars < minimum) {
            throw new IllegalArgumentException("Cần giữ ít nhất " + minimum + " lỗ sao đã ép hoặc đã cường hóa.");
        }
        if (targetStars == 0) {
            item.itemOptions.removeIf(option -> optionId(option) == OPENED_STARS_OPTION);
        } else {
            setOptionValue(item, OPENED_STARS_OPTION, targetStars);
        }
    }

    private static void applyActivation(Item item, int setId) {
        if (!supportsActivation(item) || (setId != NO_ACTIVATION
                && supportedSets(item).stream().noneMatch(set -> set.id() == setId))) {
            throw new IllegalArgumentException("Bộ kích hoạt không phù hợp với hành tinh của trang bị.");
        }
        if (setId == NO_ACTIVATION) {
            item.itemOptions.removeIf(option -> isActivationOption(optionId(option)));
            return;
        }
        ItemOption existing = item.getOptionById(setId);
        int colorParam = existing != null && existing.param == 1 ? 1 : 0;
        List<ItemOption> markers = new ArrayList<>();
        markers.add(newOption(setId, colorParam));
        for (int effect : ItemService.gI().getOptionIdsBySKH(setId)) {
            markers.add(newOption(effect, colorParam));
        }
        item.itemOptions.removeIf(option -> isActivationOption(optionId(option)));
        item.itemOptions.addAll(0, markers);
    }

    private static Map<Integer, Integer> activationByOption() {
        Map<Integer, Integer> tags = new LinkedHashMap<>();
        ItemService items = ItemService.gI();
        for (int planet = ConstPlayer.TRAI_DAT; planet <= ConstPlayer.XAYDA; planet++) {
            for (int setId : items.getActivationSetIdsForPlanet(planet)) {
                tags.put(setId, setId);
                for (int effect : items.getOptionIdsBySKH(setId)) {
                    tags.put(effect, setId);
                }
            }
        }
        return Map.copyOf(tags);
    }

    private static void setOptionValue(Item item, int id, int value) {
        ItemOption current = item.getOptionById(id);
        if (current == null) {
            item.itemOptions.add(newOption(id, value));
        } else {
            current.param = value;
            item.itemOptions.removeIf(option -> option != current && optionId(option) == id);
        }
    }

    private static int optionValue(Item item, int id) {
        if (item != null && item.itemOptions != null) {
            for (ItemOption option : item.itemOptions) {
                if (optionId(option) == id) {
                    return option.param;
                }
            }
        }
        return 0;
    }

    private static int optionId(ItemOption option) {
        return option == null || option.optionTemplate == null ? -1 : option.optionTemplate.id;
    }

    private static ItemOptionTemplate configuredOption(int id) {
        if (id >= 0 && id < Manager.ITEM_OPTION_TEMPLATES.size()) {
            ItemOptionTemplate template = ItemService.gI().getItemOptionTemplate(id);
            if (template != null && template.id == id) {
                return template;
            }
        }
        return null;
    }

    private static ItemOption newOption(int id, int value) {
        ItemOptionTemplate option = configuredOption(id);
        if (option == null) {
            throw new IllegalArgumentException("Máy chủ chưa cấu hình chỉ số " + id + ".");
        }
        return new ItemOption(option, value);
    }
}
