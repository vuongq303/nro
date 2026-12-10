package nro.models.combine;

import nro.models.consts.ConstNpc;
import nro.models.item.Item;
import nro.models.player.Player;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services.Service;
import nro.models.utils.Util;

/**
 *
 * @author By Mr Blue
 */

public class LamPhepNhapDa {

    private static final int GOLD_TAO_DA = 10_000_000;  // Lượng vàng cần thiết
    private static final int RATIO_TAO_DA = 80;  // Tỉ lệ thành công
    private static final int FRAGMENT_ID = 225;
    private static final int WATER_ID = 226;
    private static final int REQUIRED_FRAGMENTS = 10;

    public static void showInfoCombine(Player player) {
        if (player.combineNew.itemsCombine.size() != 2) {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, "Cần đặt đúng 2 vật phẩm!", "Đóng");
            return;
        }

        if (findIngredients(player) == null) {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                    "Cần 10 Mảnh đá vụn và 1 Bình nước phép.", "Đóng");
            return;
        }

        player.combineNew.goldCombine = GOLD_TAO_DA;
        player.combineNew.ratioCombine = RATIO_TAO_DA;

        String npcSay = "|2|Tỉ lệ thành công: " + RATIO_TAO_DA + "%\n"
                      + "|2|Cần: " + Util.numberToMoney(GOLD_TAO_DA) + " vàng\n";

        if (player.inventory.gold < GOLD_TAO_DA) {
            npcSay += "|7|Còn thiếu " + Util.powerToString(GOLD_TAO_DA - player.inventory.gold) + " vàng\n";
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, npcSay, "Đóng");
        } else {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.MENU_START_COMBINE, npcSay,
                    "Nâng cấp\n" + Util.numberToMoney(GOLD_TAO_DA) + " vàng\n", "Từ chối");
        }
    }

    public static void lamphepnhapda(Player player) {
        if (player.combineNew.itemsCombine.size() != 2) {
            Service.gI().sendThongBao(player, "Cần đặt đúng 2 vật phẩm!");
            return;
        }

        Ingredients ingredients = findIngredients(player);
        if (ingredients == null) {
            Service.gI().sendThongBao(player, "Cần 10 Mảnh đá vụn và 1 Bình nước phép.");
            return;
        }

        if (player.inventory.gold < GOLD_TAO_DA) {
            Service.gI().sendThongBao(player, "Không đủ vàng để thực hiện!");
            return;
        }

        // Trừ nguyên liệu và vàng
        player.inventory.gold -= GOLD_TAO_DA;
        InventoryService.gI().subQuantityItemsBag(player, ingredients.fragments(), REQUIRED_FRAGMENTS);
        InventoryService.gI().subQuantityItemsBag(player, ingredients.water(), 1);

        // Xác suất tạo đá mới
        if (Util.isTrue(RATIO_TAO_DA, 100)) {
            int randomId = Util.nextInt(220, 224);
            Item newItem = new Item();
            newItem.template = ItemService.gI().getTemplate(randomId);
            newItem.quantity = 1;
            InventoryService.gI().addItemBag(player, newItem);
            CombineService.gI().sendEffectSuccessCombine(player);
            Service.gI().sendThongBao(player, "Chúc mừng! Bạn đã chế tạo thành công.");
        } else {
            CombineService.gI().sendEffectFailCombine(player);
            Service.gI().sendThongBao(player, "Thất bại! Nguyên liệu đã bị mất.");
        }

        InventoryService.gI().sendItemBags(player);
        Service.gI().sendMoney(player);
        CombineService.gI().reOpenItemCombine(player);
    }

    private static Ingredients findIngredients(Player player) {
        Item fragments = null;
        Item water = null;
        for (Item item : player.combineNew.itemsCombine) {
            if (item == null || !item.isNotNullItem() || !player.inventory.itemsBag.contains(item)) {
                return null;
            }
            if (item.template.id == FRAGMENT_ID) {
                fragments = item;
            } else if (item.template.id == WATER_ID) {
                water = item;
            }
        }
        if (fragments == null || fragments.quantity < REQUIRED_FRAGMENTS || water == null || water.quantity < 1) {
            return null;
        }
        return new Ingredients(fragments, water);
    }

    private record Ingredients(Item fragments, Item water) {
    }
}