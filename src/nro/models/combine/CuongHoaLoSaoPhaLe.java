package nro.models.combine;

import java.util.Comparator;
import nro.models.consts.ConstNpc;
import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.player.Player;
import nro.models.services.InventoryService;
import nro.models.services.Service;
import nro.models.utils.Util;

public class CuongHoaLoSaoPhaLe {

    private static final int COST = 250_000_000;
    private static final int FIRST_STRENGTHENED_SLOT = 8;
    private static final int HEMATITE_ID = 1423;
    private static final int CHISEL_ID = 1438;

    public static void showInfoCombine(Player player) {
        try {
            Materials materials = selectMaterials(player);
            int slot = materials.slot();
            String text = materials.equipment().template.name
                    + "\nCường hóa ô sao pha lê thứ " + slot
                    + "\nTỉ lệ thành công: " + successRate(slot) + "%"
                    + "\nCần 1 " + materials.hematite().template.name + " và 1 " + materials.chisel().template.name
                    + "\nCần " + Util.numberToMoney(COST) + " vàng";
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.MENU_START_COMBINE, text, "Cường hóa", "Từ chối");
        } catch (IllegalArgumentException invalid) {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, invalid.getMessage(), "Đóng");
        }
    }

    public static void cuongHoaLoSaoPhaLe(Player player) {
        Materials materials;
        try {
            materials = selectMaterials(player);
        } catch (IllegalArgumentException invalid) {
            Service.gI().sendThongBao(player, invalid.getMessage());
            return;
        }

        Item item = materials.equipment();
        int slot = materials.slot();
        player.inventory.gold -= COST;
        InventoryService.gI().subQuantityItemsBag(player, materials.hematite(), 1);
        InventoryService.gI().subQuantityItemsBag(player, materials.chisel(), 1);
        if (Util.isTrue(successRate(slot), 100)) {
            if (!item.isHaveOption(218)) {
                item.itemOptions.add(new ItemOption(218, 0));
            }
            if (materials.strengthened() == null) {
                item.itemOptions.add(new ItemOption(228, slot));
            } else {
                materials.strengthened().param = slot;
                item.itemOptions.removeIf(option -> option != materials.strengthened()
                        && option != null && option.optionTemplate != null && option.optionTemplate.id == 228);
            }
            CombineService.gI().sendEffectSuccessCombine(player);
            CombineService.gI().baHatMit.npcChat(player, "Chúc mừng con nhé");
        } else {
            CombineService.gI().sendEffectFailCombine(player);
        }
        Service.gI().sendMoney(player);
        InventoryService.gI().sendItemBags(player);
        CombineService.gI().reOpenItemCombine(player);
        CombineService.gI().sendEffectCombineDB(player, item.template.iconID);
    }

    private static int successRate(int slot) {
        return slot == FIRST_STRENGTHENED_SLOT ? 100 : 25;
    }

    private static Materials selectMaterials(Player player) {
        if (InventoryService.gI().getCountEmptyBag(player) == 0) {
            throw new IllegalArgumentException("Hành trang cần ít nhất 1 chỗ trống.");
        }
        if (player.combineNew.itemsCombine.size() != 3) {
            throw new IllegalArgumentException("Cần trang bị, 1 Hematite và 1 Dùi đục.");
        }
        Item equipment = null;
        Item hematite = null;
        Item chisel = null;
        for (Item item : player.combineNew.itemsCombine) {
            if (item == null || !item.isNotNullItem() || item.quantity < 1 || !player.inventory.itemsBag.contains(item)) {
                throw new IllegalArgumentException("Vật phẩm không còn trong hành trang.");
            }
            if (CombineSystem.isTrangBiPhaLeHoa(item)) {
                equipment = item;
            } else if (item.template.id == HEMATITE_ID) {
                hematite = item;
            } else if (item.template.id == CHISEL_ID) {
                chisel = item;
            }
        }
        if (equipment == null || hematite == null || chisel == null) {
            throw new IllegalArgumentException("Cần trang bị, 1 Hematite và 1 Dùi đục.");
        }

        ItemOption filled = equipment.getOptionById(102);
        ItemOption sockets = equipment.getOptionById(107);
        ItemOption strengthened = equipment.itemOptions.stream()
                .filter(option -> option != null && option.optionTemplate != null && option.optionTemplate.id == 228)
                .max(Comparator.comparingInt(option -> option.param)).orElse(null);
        int slot = strengthened == null || strengthened.param < FIRST_STRENGTHENED_SLOT
                ? FIRST_STRENGTHENED_SLOT : strengthened.param + 1;
        if (slot > CombineService.MAX_STAR_ITEM) {
            throw new IllegalArgumentException("Trang bị đã cường hóa lỗ sao thứ " + CombineService.MAX_STAR_ITEM + ".");
        }
        if (filled == null || filled.param < 7) {
            throw new IllegalArgumentException("Trang bị cần ép đủ 7 sao đầu để cường hóa.");
        }
        if (sockets == null || sockets.param < slot || sockets.param > CombineService.MAX_STAR_ITEM) {
            throw new IllegalArgumentException("Trang bị phải mở lỗ sao thứ " + slot + " trước khi cường hóa.");
        }
        if (filled.param >= slot) {
            throw new IllegalArgumentException("Lỗ sao thứ " + slot + " đã được ép sao.");
        }
        if (player.inventory.gold < COST) {
            throw new IllegalArgumentException("Cần " + Util.numberToMoney(COST) + " vàng để cường hóa.");
        }
        return new Materials(equipment, hematite, chisel, strengthened, slot);
    }

    private record Materials(Item equipment, Item hematite, Item chisel, ItemOption strengthened, int slot) {
    }
}
