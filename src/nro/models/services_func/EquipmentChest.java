package nro.models.services_func;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.IntStream;
import nro.models.consts.ConstItem;
import nro.models.consts.ConstNpc;
import nro.models.item.Item;
import nro.models.map.Zone;
import nro.models.map.service.NpcService;
import nro.models.player.Player;
import nro.models.player_system.Template;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services.RewardService;
import nro.models.services.Service;
import nro.models.skill.Skill;
import nro.models.utils.SkillUtil;
import nro.models.utils.Util;

public final class EquipmentChest {

    public static final int SELECT_TIER_MENU = 197830;

    private static final int RADAR_CHEST = 1397;
    private static final int SHOES_CHEST = 1398;
    private static final int RING_CHEST = 1399;
    private static final int GLOVES_CHEST = 1400;
    private static final int SHIRT_CHEST = 1401;
    private static final int PANTS_CHEST = 1402;
    private static final int BOOK_CHEST = 1403;
    private static final int DIVINE_TIER = 13;
    private static final int FIRST_ANGEL_ITEM = 1048;
    private static final int LAST_ANGEL_ITEM = 1062;
    private static final byte ANY_PLANET = 3;

    private static final Map<Player, TierSelection> pending = Collections.synchronizedMap(new WeakHashMap<>());

    private EquipmentChest() {
    }

    public static void open(Player player, Item chest) {
        List<Item> bag = player.inventory.itemsBag;
        synchronized (bag) {
            pending.remove(player);
            if (chest.quantity < 1 || !bag.contains(chest)) {
                return;
            }
            if (chest.template.id == BOOK_CHEST) {
                openBook(player, chest);
                return;
            }
            List<Integer> tiers = availableGear(player, chest.template.id).stream()
                    .map(item -> (int) item.level)
                    .distinct()
                    .sorted()
                    .toList();
            if (tiers.isEmpty()) {
                Service.gI().sendThongBao(player, "Hiện chưa có trang bị phù hợp để mở rương này.");
                return;
            }
            String[] buttons = new String[tiers.size() + 1];
            for (int i = 0; i < tiers.size(); i++) {
                buttons[i] = tierLabel(tiers.get(i));
            }
            buttons[tiers.size()] = "Hủy";
            pending.put(player, new TierSelection(chest, player.zone, tiers));
            NpcService.gI().createMenuConMeo(player, SELECT_TIER_MENU, -1,
                    "Chọn cấp trang bị muốn nhận từ " + chest.template.name + ".", buttons);
        }
    }

    public static void selectTier(Player player, int selected) {
        List<Item> bag = player.inventory.itemsBag;
        synchronized (bag) {
            if (player.idMark.getIndexMenu() != SELECT_TIER_MENU) {
                return;
            }
            TierSelection choice = pending.remove(player);
            player.idMark.setIndexMenu(ConstNpc.IGNORE_MENU);
            if (choice == null || selected < 0 || selected >= choice.tiers().size()) {
                return;
            }
            Item chest = choice.chest();
            if (player.zone != choice.zone() || chest.quantity < 1 || !bag.contains(chest)) {
                Service.gI().sendThongBao(player, "Rương đã thay đổi. Hãy chọn lại trong hành trang.");
                return;
            }
            int level = choice.tiers().get(selected);
            List<Template.ItemTemplate> options = availableGear(player, chest.template.id).stream()
                    .filter(item -> item.level == level)
                    .toList();
            if (options.isEmpty()) {
                Service.gI().sendThongBao(player, "Hiện chưa có trang bị phù hợp ở cấp này.");
                return;
            }
            receiveReward(player, chest, options.get(Util.nextInt(options.size())));
        }
    }

    private static List<Template.ItemTemplate> availableGear(Player player, int chestId) {
        int type = switch (chestId) {
            case SHIRT_CHEST -> 0;
            case PANTS_CHEST -> 1;
            case GLOVES_CHEST -> 2;
            case SHOES_CHEST -> 3;
            case RADAR_CHEST, RING_CHEST -> 4;
            default -> -1;
        };
        if (type < 0 || player.gender < 0 || player.gender >= ANY_PLANET) {
            return List.of();
        }
        short[] baseIds = ConstItem.TrangBiKichHoat[type][player.gender];
        IntStream baseGear = IntStream.range(0, baseIds.length).map(index -> baseIds[index]);
        IntStream angelGear = IntStream.rangeClosed(FIRST_ANGEL_ITEM, LAST_ANGEL_ITEM);
        return IntStream.concat(baseGear, angelGear)
                .filter(id -> id < Manager.ITEM_TEMPLATES.size() && Manager.ITEM_TEMPLATES.get(id).id == id)
                .mapToObj(Manager.ITEM_TEMPLATES::get)
                .filter(item -> item.type == type && item.level > 0 && matchesPlanet(player, item))
                .filter(item -> chestId != RADAR_CHEST || item.level < DIVINE_TIER)
                .filter(item -> chestId != RING_CHEST || item.level >= DIVINE_TIER)
                .toList();
    }

    private static String tierLabel(int level) {
        return switch (level) {
            case 13 -> "Thần linh";
            case 14 -> "Hủy diệt";
            case 15 -> "Thiên sứ";
            default -> "Cấp " + level;
        };
    }

    private static void openBook(Player player, Item chest) {
        List<Template.ItemTemplate> books = Manager.ITEM_TEMPLATES.stream()
                .filter(item -> item.type == 7 && matchesPlanet(player, item))
                .filter(EquipmentChest::hasNativeBookSkill)
                .toList();
        if (books.isEmpty()) {
            Service.gI().sendThongBao(player, "Hiện chưa có sách kỹ năng phù hợp với hành tinh của bạn.");
            return;
        }
        List<Template.ItemTemplate> learnable = books.stream()
                .filter(book -> canLearnNow(player, book))
                .toList();
        List<Template.ItemTemplate> options = learnable.isEmpty() ? books : learnable;
        receiveReward(player, chest, options.get(Util.nextInt(options.size())));
    }

    private static boolean hasNativeBookSkill(Template.ItemTemplate book) {
        int skillId = SkillUtil.getTempSkillSkillByItemID(book.id);
        if (skillId < 0 || book.level < 1 || book.level > 7 || book.name == null || book.name.isEmpty()
                || book.name.charAt(book.name.length() - 1) != '0' + book.level) {
            return false;
        }
        Template.SkillTemplate skill = SkillUtil.findSkillTemplate(skillId);
        return skill != null && skill.skillss != null && skill.skillss.size() >= book.level
                && skill.skillss.get(book.level - 1) != null;
    }

    private static boolean canLearnNow(Player player, Template.ItemTemplate book) {
        Skill current = SkillUtil.getSkillByItemID(player, book.id);
        return current != null && current.point + 1 == book.level && player.nPoint.power >= book.strRequire;
    }

    private static boolean matchesPlanet(Player player, Template.ItemTemplate item) {
        return item.gender == player.gender || item.gender == ANY_PLANET;
    }

    public static boolean hasEquipmentReward(Template.ItemTemplate template) {
        if (template.type < 0 || template.type > 4 || template.level < 1) {
            return false;
        }
        if (template.id >= FIRST_ANGEL_ITEM && template.id <= LAST_ANGEL_ITEM) {
            return true;
        }
        for (short[] planet : ConstItem.TrangBiKichHoat[template.type]) {
            for (short id : planet) {
                if (id == template.id) {
                    return true;
                }
            }
        }
        return false;
    }

    public static Item createReward(Template.ItemTemplate template) {
        ItemService items = ItemService.gI();
        Item reward = items.createNewItem(template.id);
        if (template.type <= 4) {
            RewardService.gI().initChiSoItem(reward);
        }
        if (reward.itemOptions.isEmpty()) {
            reward.itemOptions.addAll(items.getDefaultItemOptions(template));
        }
        reward.info = reward.getInfo();
        return reward;
    }

    private static void receiveReward(Player player, Item chest, Template.ItemTemplate template) {
        Item reward = createReward(template);
        InventoryService inventory = InventoryService.gI();
        if (!inventory.addItemBag(player, reward)) {
            Service.gI().sendThongBao(player, "Hành trang không đủ chỗ để nhận phần thưởng.");
            return;
        }
        inventory.subQuantityItemsBag(player, chest, 1);
        inventory.sendItemBags(player);
        Service.gI().sendThongBao(player, "Bạn nhận được " + template.name + ".");
    }

    private record TierSelection(Item chest, Zone zone, List<Integer> tiers) {
    }
}
