package nro.models.combine;

import nro.models.consts.ConstNpc;
import nro.models.item.Item;
import nro.models.player.Player;
import nro.models.services.InventoryService;
import nro.models.services.Service;
import nro.models.utils.Util;

/**
 *
 * @author By Mr Blue
 */
public class PhaLeHoaTrangBi {

    public static void showInfoCombine(Player player) {
        if (player.combineNew.itemsCombine.size() != 1) {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, "Hãy chọn 1 vật phẩm để pha lê hóa", "Đóng");
            return;
        }

        Item item = player.combineNew.itemsCombine.get(0);
        if (!CombineSystem.isTrangBiPhaLeHoa(item)) {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, "Vật phẩm này không thể đục lỗ", "Đóng");
            return;
        }

        Item.ItemOption sockets = item.getOptionById(107);
        int star = sockets == null ? 0 : sockets.param;
        if (!canOpenSocket(star)) {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU, "Vật phẩm đã đạt tối đa sao pha lê", "Đóng");
            return;
        }

        int gold = CombineSystem.getGoldPhaLeHoa(star);
        int gem = CombineSystem.getGemPhaLeHoa(star);
        if (player.inventory.gold < gold || player.inventory.gem < gem) {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                    "Cần " + Util.numberToMoney(gold) + " vàng và " + gem + " ngọc.", "Đóng");
            return;
        }

        StringBuilder npcSay = new StringBuilder(item.template.name).append("\n|2|");
        for (Item.ItemOption option : item.itemOptions) {
            if (option.optionTemplate.id != 102) {
                npcSay.append(option.getOptionString()).append("\n");
            }
        }
        npcSay.append("|7|Tỉ lệ thành công: ").append(getRatio(star)).append("%\n")
                .append("|1|Cần ").append(Util.numberToMoney(gold)).append(" vàng");
        CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.MENU_START_COMBINE, npcSay.toString(),
                "Nâng cấp\ncần " + gem + " ngọc", "Nâng cấp 10 lần", "Nâng cấp 100 lần");
    }

    public static float getRatio(int star) {
        switch (star) {
            case 0:
                return 50f;
            case 1:
                return 20f;
            case 2:
                return 10f;
            case 3:
                return 5f;
            case 4:
                return 1f;
            case 5:
                return 0.7f;
            case 6:
                return 0.5f;
            case 7:
                return 0.1f;
            case 8:
                return 0.1f;
        }

        return 0;
    }

    private static boolean canOpenSocket(int star) {
        return star >= 0 && star < CombineService.MAX_STAR_ITEM && getRatio(star) > 0;
    }

    public static void phaLeHoa(Player player, int... counts) {
        if (!Util.canDoWithTime(player.idMark.getLastTimeCombine(), 500)) {
            return;
        }
        player.idMark.setLastTimeCombine(System.currentTimeMillis());

        if (player.combineNew.itemsCombine.size() != 1) {
            return;
        }
        Item item = player.combineNew.itemsCombine.get(0);
        if (!CombineSystem.isTrangBiPhaLeHoa(item) || !player.inventory.itemsBag.contains(item)) {
            Service.gI().sendThongBao(player, "Trang bị không còn trong hành trang hoặc không thể đục lỗ.");
            return;
        }

        Item.ItemOption sockets = item.getOptionById(107);
        int star = sockets == null ? 0 : sockets.param;
        if (!canOpenSocket(star)) {
            Service.gI().sendThongBao(player, "Vật phẩm đã đạt tối đa sao pha lê.");
            return;
        }

        int gold = CombineSystem.getGoldPhaLeHoa(star);
        int gem = CombineSystem.getGemPhaLeHoa(star);
        if (player.inventory.gold < gold || player.inventory.gem < gem) {
            Service.gI().sendThongBao(player, "Cần " + Util.numberToMoney(gold) + " vàng và " + gem + " ngọc.");
            return;
        }

        int attempts = counts.length == 0 ? 1 : counts[0];
        boolean success = false;
        for (int attempt = 0; attempt < attempts && player.inventory.gold >= gold && player.inventory.gem >= gem; attempt++) {
            player.inventory.gold -= gold;
            player.inventory.gem -= gem;
            if (Util.isTrue(getRatio(star), 100)) {
                success = true;
                break;
            }
        }
        if (success) {
            if (sockets == null) {
                item.itemOptions.add(new Item.ItemOption(107, star + 1));
            } else {
                sockets.param = star + 1;
            }
            CombineService.gI().sendEffectSuccessCombine(player);
            CombineService.gI().baHatMit.npcChat(player, "Chúc mừng con nhé");
        } else {
            CombineService.gI().sendEffectFailCombine(player);
            String[] messages = {
                "Tay run à, đập kiểu gì thế?",
                "Lại xịt rồi, hahaha...",
                "Ngon bắt được con lợn béo rồi...!",
                "Làm lại đi, biết đâu lần sau đỏ!",
                "Lần sau nhớ khấn trước khi đập!",
                "Hên xui thôi mà, đừng cay!",
                "Kỹ năng quá kém?",
                "Còn vàng còn ngọc, đập tiếp đi!"
            };
            CombineService.gI().baHatMit.npcChat(player, messages[Util.nextInt(messages.length)]);
        }
        InventoryService.gI().sendItemBags(player);
        Service.gI().sendMoney(player);
        CombineService.gI().reOpenItemCombine(player);
    }
}
