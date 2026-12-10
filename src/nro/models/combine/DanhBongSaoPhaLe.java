package nro.models.combine;

import nro.models.consts.ConstNpc;
import nro.models.player.Player;
import nro.models.utils.Util;

public class DanhBongSaoPhaLe {

    private static final int CRYSTAL_FIRST = 1416;
    private static final int POLISHING_STONE = 1439;
    private static final int GOLD_COST = 100_000_000;
    private static final int CHANCE = 100;
    private static final String MATERIALS = "Cần 2 Sao Pha Lê cấp 2 và 1 đá mài";

    public static void showInfoCombine(Player player) {
        var npc = CombineService.gI().baHatMit;
        if (CrystalCraft.select(player, CRYSTAL_FIRST, 2, POLISHING_STONE) == null) {
            npc.createOtherMenu(player, ConstNpc.IGNORE_MENU, MATERIALS, "Đóng");
            return;
        }

        String text = "|2|Nâng cấp Sao Pha Lê cấp 2 lên Sao Pha Lê lấp lánh\n"
                + "|2|Tỉ lệ thành công: " + CHANCE + "%\n|2|" + MATERIALS
                + "\n|2|Cần " + Util.numberToMoney(GOLD_COST) + " vàng";
        if (player.inventory.gold < GOLD_COST) {
            npc.createOtherMenu(player, ConstNpc.IGNORE_MENU, text + "\n|7|Còn thiếu "
                    + Util.numberToMoney(GOLD_COST - player.inventory.gold) + " vàng", "Đóng");
        } else {
            npc.createOtherMenu(player, ConstNpc.MENU_START_COMBINE, text,
                    "Nâng cấp\n" + Util.numberToMoney(GOLD_COST) + " vàng", "Từ chối");
        }
    }

    public static void danhBongSaoPhaLe(Player player) {
        CrystalCraft.craft(player, CRYSTAL_FIRST, 2, POLISHING_STONE, 1426 - CRYSTAL_FIRST,
                1, GOLD_COST, 0, CHANCE, MATERIALS);
    }
}
