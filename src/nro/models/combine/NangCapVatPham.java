package nro.models.combine;

import java.util.List;
import java.util.function.IntPredicate;
import nro.models.consts.ConstNpc;
import nro.models.consts.ConstTaskBadges;
import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.player.Player;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services.Service;
import nro.models.task.BadgesTaskService;
import nro.models.utils.Util;

public class NangCapVatPham {

    static final int UPGRADE_LEVEL_OPTION = 72;
    private static final int DOWNGRADE_COUNT_OPTION = 209;
    private static final int PROTECTION_STONE = 987;
    private static final int MAX_OPTION_PARAM = 65_535;
    private static final String ITEM_SELECTION_HELP = "Hãy chọn 1 trang bị và 1 loại đá nâng cấp phù hợp.";
    private static final String[] FAIL_MESSAGES = {
        "Lần này xui thôi, đập tiếp đi!",
        "Càng cay, càng phải đập!",
        "Bình tĩnh, chưa lên thì mai lên!",
        "Thất bại là mẹ thành công!",
        "Đập thế này thì phá sản sớm thôi!",
        "Lại xịt, nhân phẩm đang ngủ à?",
        "Ai đó gọi thầy độ chưa?"
    };

    public static void showInfoCombine(Player player) {
        synchronized (player.inventory.itemsBag) {
            try {
                Upgrade upgrade = prepareUpgrade(player);
                String preview = upgradePreview(upgrade, player.inventory.gold);
                String shortage = missingRequirement(upgrade, player.inventory.gold);
                var npc = CombineService.gI().baHatMit;
                if (shortage != null) {
                    npc.createOtherMenu(player, ConstNpc.IGNORE_MENU, preview + "\n" + shortage, "Đóng");
                    return;
                }
                String protection = upgrade.selection().protection() == null
                        ? "" : "\nCần tốn " + upgrade.protectionStones() + " đá bảo vệ";
                npc.createOtherMenu(player, ConstNpc.MENU_START_COMBINE, preview,
                        "Nâng cấp\n" + Util.numberToMoney(upgrade.gold()) + " vàng" + protection, "Từ chối");
            } catch (IllegalArgumentException invalid) {
                CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, invalid.getMessage(), "Đóng");
            }
        }
    }

    public static void nangCapVatPham(Player player) {
        synchronized (player.inventory.itemsBag) {
            Upgrade upgrade;
            try {
                upgrade = prepareUpgrade(player);
            } catch (IllegalArgumentException invalid) {
                Service.gI().sendThongBao(player, invalid.getMessage());
                return;
            }
            String shortage = missingRequirement(upgrade, player.inventory.gold);
            if (shortage != null) {
                Service.gI().sendThongBao(player, shortage);
                return;
            }

            Selection selection = upgrade.selection();
            Item equipment = selection.equipment();
            ItemOption primary = upgrade.primary();
            ItemOption secondary = upgrade.secondary();
            if (!equipment.itemOptions.contains(primary)) {
                equipment.itemOptions.add(primary);
            }
            if (secondary != null && !equipment.itemOptions.contains(secondary)) {
                equipment.itemOptions.add(secondary);
            }
            player.inventory.gold -= upgrade.gold();
            InventoryService inventory = InventoryService.gI();
            inventory.subQuantityItemsBag(player, selection.stone(), upgrade.stones());
            if (selection.protection() != null) {
                inventory.subQuantityItemsBag(player, selection.protection(), upgrade.protectionStones());
            }

            CombineService combine = CombineService.gI();
            if (Util.isTrue(upgrade.chance(), 100)) {
                primary.param = upgrade.nextPrimary();
                if (secondary != null) {
                    secondary.param = upgrade.nextSecondary();
                }
                if (upgrade.levelOption() == null) {
                    equipment.itemOptions.add(new ItemOption(UPGRADE_LEVEL_OPTION, 1));
                } else {
                    upgrade.levelOption().param++;
                }
                combine.sendEffectSuccessCombine(player);
                combine.baHatMit.npcChat(player, "Chúc mừng con nhé");
                if (upgrade.level() == 7) {
                    BadgesTaskService.updateCountBagesTask(player, ConstTaskBadges.THANH_DAP_DO_7, 1);
                }
            } else {
                if (upgrade.canDowngrade()) {
                    lowerStat(primary);
                    if (secondary != null) {
                        lowerStat(secondary);
                    }
                    upgrade.levelOption().param--;
                    equipment.addOptionParam(DOWNGRADE_COUNT_OPTION, 1);
                }
                combine.sendEffectFailCombine(player);
                combine.baHatMit.npcChat(player, FAIL_MESSAGES[Util.nextInt(FAIL_MESSAGES.length)]);
            }
            equipment.info = equipment.getInfo();
            inventory.sendItemBags(player);
            Service.gI().sendMoney(player);
            combine.reOpenItemCombine(player);
            player.combineNew.itemsCombine.clear();
        }
    }

    static boolean isPrimaryStat(int type, int optionId) {
        return switch (type) {
            case 0 -> optionId == 47;
            case 1 -> optionId == 6 || optionId == 22;
            case 2 -> optionId == 0;
            case 3 -> optionId == 7 || optionId == 23;
            case 4 -> optionId == 14;
            default -> false;
        };
    }

    static boolean isSecondaryStat(int type, int optionId) {
        return type == 1 && optionId == 27 || type == 3 && optionId == 28;
    }

    private static Upgrade prepareUpgrade(Player player) {
        Selection selection = selectedItems(player);
        Item equipment = selection.equipment();
        ItemOption levelOption = findOption(equipment.itemOptions, id -> id == UPGRADE_LEVEL_OPTION);
        int level = levelOption == null ? 0 : levelOption.param;
        if (level >= CombineService.MAX_LEVEL_ITEM) {
            throw new IllegalArgumentException("Trang bị của ngươi đã đạt cấp tối đa");
        }
        if (level < 0) {
            throw new IllegalArgumentException("Cấp nâng của trang bị không hợp lệ.");
        }

        UpgradeStats stats = upgradeStats(equipment, level);
        ItemOption primary = stats.primary();
        ItemOption secondary = stats.secondary();
        return new Upgrade(selection, levelOption, level, primary, secondary, increasedStat(primary),
                secondary == null ? 0 : increasedStat(secondary));
    }

    static UpgradeStats upgradeStats(Item equipment, int level) {
        int type = equipment.template.type;
        ItemOption primary = findOption(equipment.itemOptions, id -> isPrimaryStat(type, id));
        ItemOption secondary = findOption(equipment.itemOptions, id -> isSecondaryStat(type, id));
        if (primary == null) {
            List<ItemOption> defaults = ItemService.gI().getDefaultItemOptions(equipment.template);
            primary = findOption(defaults, id -> isPrimaryStat(type, id));
            if (primary == null) {
                throw new IllegalArgumentException("Trang bị thiếu chỉ số gốc cần nâng cấp.");
            }
            applyExistingLevel(primary, level);
            if (secondary == null) {
                secondary = findOption(defaults, id -> isSecondaryStat(type, id));
                if (secondary != null) {
                    applyExistingLevel(secondary, level);
                }
            }
        }

        return new UpgradeStats(primary, secondary);
    }

    private static Selection selectedItems(Player player) {
        List<Item> selection = player.combineNew.itemsCombine;
        if (selection.size() < 2 || selection.size() > 3) {
            throw new IllegalArgumentException(ITEM_SELECTION_HELP);
        }
        Item equipment = null;
        Item stone = null;
        Item protection = null;
        for (Item item : selection) {
            if (item == null || !item.isNotNullItem() || item.quantity < 1 || !player.inventory.itemsBag.contains(item)) {
                throw new IllegalArgumentException("Vật phẩm đã thay đổi. Hãy chọn lại trong hành trang.");
            }
            int type = item.template.type;
            if (type >= 0 && type < 5 && equipment == null) {
                equipment = item;
            } else if (item.template.id == PROTECTION_STONE && protection == null) {
                protection = item;
            } else if (type == 14 && stone == null) {
                stone = item;
            } else {
                throw new IllegalArgumentException(ITEM_SELECTION_HELP);
            }
        }
        if (!CombineSystem.isCoupleItemNangCapCheck(equipment, stone)) {
            throw new IllegalArgumentException(ITEM_SELECTION_HELP);
        }
        return new Selection(equipment, stone, protection);
    }

    private static ItemOption findOption(List<ItemOption> options, IntPredicate matches) {
        for (ItemOption option : options) {
            if (option != null && option.optionTemplate != null && matches.test(option.optionTemplate.id)) {
                return option;
            }
        }
        return null;
    }

    private static void applyExistingLevel(ItemOption option, int level) {
        for (int step = 0; step < level; step++) {
            option.param = increasedStat(option);
        }
    }

    static int increasedStat(ItemOption option) {
        long value = option.param + Math.max(1L, option.param * 10L / 100);
        int id = option.optionTemplate.id;
        int limit = id == 6 || id == 7 ? Integer.MAX_VALUE : MAX_OPTION_PARAM;
        if (option.param < 0 || value > limit) {
            throw new IllegalArgumentException("Chỉ số của trang bị không nằm trong giới hạn nâng cấp.");
        }
        return (int) value;
    }

    private static void lowerStat(ItemOption option) {
        option.param = (int) Math.max(0L, option.param - Math.max(1L, option.param * 11L / 100));
    }

    private static String missingRequirement(Upgrade upgrade, long gold) {
        Selection selection = upgrade.selection();
        Item stone = selection.stone();
        if (stone.quantity < upgrade.stones()) {
            return "Còn thiếu " + (upgrade.stones() - stone.quantity) + " " + stone.template.name;
        }
        if (gold < upgrade.gold()) {
            return "Không đủ vàng để thực hiện";
        }
        if (selection.protection() != null && selection.protection().quantity < upgrade.protectionStones()) {
            return "Còn thiếu " + (upgrade.protectionStones() - selection.protection().quantity) + " đá bảo vệ";
        }
        return null;
    }

    private static String upgradePreview(Upgrade upgrade, long gold) {
        Selection selection = upgrade.selection();
        Item equipment = selection.equipment();
        StringBuilder text = new StringBuilder("|2|Hiện tại ").append(equipment.template.name)
                .append(" (+").append(upgrade.level()).append(")\n|0|");
        for (ItemOption option : equipment.itemOptions) {
            if (option.optionTemplate.id != UPGRADE_LEVEL_OPTION) {
                text.append(option.getOptionString()).append('\n');
            }
        }
        if (!equipment.itemOptions.contains(upgrade.primary())) {
            text.append("Sẽ khôi phục chỉ số gốc khi nâng cấp.\n");
        }
        text.append("|2|Sau khi nâng cấp (+").append(upgrade.level() + 1).append(")\n|7|")
                .append(upgrade.primary().optionTemplate.name.replace("#", String.valueOf(upgrade.nextPrimary())));
        if (upgrade.secondary() != null) {
            text.append("\n|7|").append(upgrade.secondary().optionTemplate.name
                    .replace("#", String.valueOf(upgrade.nextSecondary())));
        }
        text.append("\n|7|Tỉ lệ thành công: ").append(upgrade.chance()).append("%\n")
                .append(upgrade.stones() > selection.stone().quantity ? "|7|" : "|1|")
                .append("Cần ").append(upgrade.stones()).append(' ').append(selection.stone().template.name)
                .append('\n').append(upgrade.gold() > gold ? "|7|" : "|1|")
                .append("Cần ").append(Util.numberToMoney(upgrade.gold())).append(" vàng");
        if (upgrade.canDowngrade()) {
            text.append("\nNếu thất bại sẽ rớt xuống (+").append(upgrade.level() - 1).append(')');
        }
        return text.toString();
    }

    record UpgradeStats(ItemOption primary, ItemOption secondary) {}

    private record Selection(Item equipment, Item stone, Item protection) {}

    private record Upgrade(Selection selection, ItemOption levelOption, int level, ItemOption primary,
                           ItemOption secondary, int nextPrimary, int nextSecondary) {
        int gold() {
            return CombineSystem.getGoldNangCapDo(level);
        }

        int stones() {
            return CombineSystem.getCountDaNangCapDo(level);
        }

        int protectionStones() {
            return CombineSystem.getCountDaBaoVe(level);
        }

        float chance() {
            return (float) CombineSystem.getTileNangCapDo(level);
        }

        boolean canDowngrade() {
            return selection.protection() == null && (level == 2 || level == 4 || level == 6);
        }
    }
}
