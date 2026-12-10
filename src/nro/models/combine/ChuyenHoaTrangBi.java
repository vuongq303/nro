package nro.models.combine;

import nro.models.consts.ConstNpc;
import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.player.Player;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services.Service;

import java.util.List;

final class ChuyenHoaTrangBi {

    private static final int GOLD_PRICE = 2_000_000_000;
    private static final int GEM_PRICE = 5_000;

    private ChuyenHoaTrangBi() {
    }

    static void showInfo(Player player, boolean gems) {
        List<Item> bag = player.inventory.itemsBag;
        synchronized (bag) {
            Transfer transfer = prepare(player, gems);
            if (transfer == null) {
                return;
            }
            StringBuilder text = new StringBuilder("|2|Hiện tại ").append(transfer.target.getName()).append('\n');
            for (ItemOption option : transfer.target.itemOptions) {
                text.append("|0|").append(option.getOptionString()).append('\n');
            }
            text.append("|2|Sau khi chuyển hóa (+").append(transfer.level).append(")\n");
            for (ItemOption option : transfer.result.itemOptions) {
                if (option.optionTemplate.id != 72) {
                    text.append("|1|").append(option.getOptionString()).append('\n');
                }
            }
            text.append("|2|Cần ").append(gems ? "5.000 ngọc" : "2 tỷ vàng");
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.MENU_START_COMBINE,
                    text.toString(), "Chuyển hóa", "Từ chối");
        }
    }

    static void transfer(Player player, boolean gems) {
        List<Item> bag = player.inventory.itemsBag;
        synchronized (bag) {
            Transfer transfer = prepare(player, gems);
            if (transfer == null) {
                return;
            }
            if (gems) {
                player.inventory.subGem(GEM_PRICE);
            } else {
                player.inventory.gold -= GOLD_PRICE;
            }
            InventoryService inventory = InventoryService.gI();
            int targetSlot = bag.indexOf(transfer.target);
            inventory.subQuantityItemsBag(player, transfer.source, 1);
            bag.set(targetSlot, transfer.result);
            player.combineNew.clearItemCombine();
            player.combineNew.itemsCombine.add(transfer.result);
            inventory.sendItemBags(player);
            Service.gI().sendMoney(player);
            CombineService.gI().reOpenItemCombine(player);
            CombineService.gI().sendEffectSuccessCombine(player);
            player.combineNew.clearItemCombine();
        }
    }

    private static Transfer prepare(Player player, boolean gems) {
        List<Item> selected = player.combineNew.itemsCombine;
        if (selected.size() != 2) {
            return reject(player, "Chọn trang bị gốc từ +4, sau đó chọn một món Thần Linh chưa nâng cấp.");
        }
        Item source = selected.get(0);
        Item target = selected.get(1);
        if (!isEligibleItem(player, source) || !isEligibleItem(player, target) || source == target) {
            return reject(player, "Trang bị đã thay đổi. Hãy chọn lại trong hành trang.");
        }
        if (!isDonor(source.template.id) && (gems || !isDivine(source.template.id))) {
            return reject(player, gems ? "Trang bị gốc phải thuộc bộ Lưỡng Long, Jean hoặc Zelot."
                    : "Trang bị gốc phải thuộc bộ Lưỡng Long, Jean, Zelot hoặc Thần Linh.");
        }
        int level = optionValue(source, 72);
        if (level < 4 || level > CombineService.MAX_LEVEL_ITEM) {
            return reject(player, "Trang bị gốc phải có cấp từ +4 đến +" + CombineService.MAX_LEVEL_ITEM + ".");
        }
        if (!isDivine(target.template.id)) {
            return reject(player, "Trang bị cần nhận cấp phải là đồ Thần Linh.");
        }
        if (optionValue(target, 72) != 0 || optionValue(target, 102) != 0) {
            return reject(player, "Đồ Thần Linh nhận cấp phải chưa nâng cấp và chưa ép sao.");
        }
        int type = target.template.type;
        if (source.template.type != type || source.template.gender != target.template.gender) {
            return reject(player, "Hai trang bị phải cùng loại và cùng hành tinh.");
        }
        if ((gems && player.inventory.getGem() < GEM_PRICE) || (!gems && player.inventory.gold < GOLD_PRICE)) {
            return reject(player, gems ? "Cần đủ 5.000 ngọc xanh." : "Cần đủ 2 tỷ vàng.");
        }
        Item result = ItemService.gI().copyItem(target);
        ItemService.gI().restoreMissingItemOptions(result);
        if (result.itemOptions.stream().noneMatch(option -> NangCapVatPham.isPrimaryStat(type, option.optionTemplate.id))) {
            List<ItemOption> defaults = ItemService.gI().getDefaultItemOptions(result.template, false);
            for (ItemOption option : defaults) {
                int id = option.optionTemplate.id;
                if (NangCapVatPham.isPrimaryStat(type, id) || NangCapVatPham.isSecondaryStat(type, id)) {
                    if (result.itemOptions.stream().noneMatch(existing -> existing.optionTemplate.id == id)) {
                        result.itemOptions.add(option);
                    }
                }
            }
            if (result.itemOptions.stream().noneMatch(option -> NangCapVatPham.isPrimaryStat(type, option.optionTemplate.id))) {
                return reject(player, "Đồ Thần Linh nhận cấp thiếu chỉ số chính.");
            }
        }
        int downgrades = optionValue(source, 209);
        double multiplier = Math.pow(1.1, level) * Math.pow(0.9, downgrades);
        result.itemOptions.removeIf(option ->
                option.optionTemplate.id == 72 || option.optionTemplate.id == 102 || isActivationOption(option.optionTemplate.id));
        boolean primaryApplied = false;
        boolean secondaryApplied = false;
        for (ItemOption option : result.itemOptions) {
            int id = option.optionTemplate.id;
            boolean primary = !primaryApplied && NangCapVatPham.isPrimaryStat(type, id);
            boolean secondary = !secondaryApplied && NangCapVatPham.isSecondaryStat(type, id);
            if (primary || secondary) {
                double adjusted = option.param * multiplier;
                if (!Double.isFinite(adjusted) || adjusted > (id == 6 || id == 7 ? Integer.MAX_VALUE : 0xFFFF)) {
                    return reject(player, "Chỉ số sau chuyển hóa vượt giới hạn.");
                }
                option.param = Math.max(1, (int) adjusted);
                primaryApplied |= primary;
                secondaryApplied |= secondary;
            }
        }

        int slotCount = Math.max(optionValue(source, 107), optionValue(target, 107));
        if (slotCount > 0) {
            result.itemOptions.removeIf(option -> option.optionTemplate.id == 107);
            result.itemOptions.add(new ItemOption(107, slotCount));
        }
        for (ItemOption option : source.itemOptions) {
            int id = option.optionTemplate.id;
            if (id == 73 || id == 107 || isActivationOption(id)
                    || NangCapVatPham.isPrimaryStat(type, id) || NangCapVatPham.isSecondaryStat(type, id)) {
                continue;
            }
            if ((id == 21 || id == 30 || id == 93 || id == 218 || id == 228)
                    && result.itemOptions.stream().anyMatch(existing ->
                            existing.optionTemplate.id == id && (id != 228 || existing.param == option.param))) {
                continue;
            }
            result.itemOptions.add(new ItemOption(option));
        }
        if (result.itemOptions.size() > Byte.MAX_VALUE) {
            return reject(player, "Trang bị sau chuyển hóa có quá nhiều chỉ số.");
        }
        return new Transfer(source, target, result, level);
    }

    private static int optionValue(Item item, int id) {
        return item.itemOptions.stream().filter(option -> option.optionTemplate.id == id)
                .mapToInt(option -> option.param).findFirst().orElse(0);
    }

    private static boolean isEligibleItem(Player player, Item item) {
        return item != null && item.isNotNullItem() && item.quantity == 1 && player.inventory.itemsBag.contains(item);
    }

    private static boolean isDonor(int id) {
        return switch (id) {
            case 233, 237, 241, 245, 249, 253, 257, 261, 265, 269, 273, 277, 281 -> true;
            default -> false;
        };
    }

    private static boolean isDivine(int id) {
        return id >= 555 && id <= 567;
    }

    private static boolean isActivationOption(int id) {
        return id == 236 || id >= 127 && id <= 144 || id >= 233 && id <= 248
                || id >= 210 && id <= 217 || id >= 224 && id <= 227;
    }

    private static Transfer reject(Player player, String reason) {
        CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, reason, "Đóng");
        return null;
    }

    private record Transfer(Item source, Item target, Item result, int level) {
    }
}
