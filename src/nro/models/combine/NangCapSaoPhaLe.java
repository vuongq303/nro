package nro.models.combine;

import nro.models.consts.ConstNpc;
import nro.models.player.Player;
import nro.models.utils.Util;

public class NangCapSaoPhaLe {

    private static final int CRYSTAL_FIRST = 441;
    private static final int HEMATITE = 1423;
    private static final int GOLD_COST = 200_000_000;
    private static final int GEM_COST = 10;
    private static final int CHANCE = 50;
    private static final String MATERIALS = "Cần 1 Sao Pha Lê cấp 1 và 1 đá Hematite";

    public static void showInfoCombine(Player player) {
        var npc = CombineService.gI().baHatMit;
        if (CrystalCraft.select(player, CRYSTAL_FIRST, 1, HEMATITE) == null) {
            npc.createOtherMenu(player, ConstNpc.IGNORE_MENU, MATERIALS, "Đóng");
            return;
        }

        String text = "|2|Nâng cấp Sao Pha Lê từ cấp 1 lên cấp 2\n"
                + "|2|Tỉ lệ thành công: " + CHANCE + "%\n|2|Cần 1 đá Hematite\n"
                + "|2|Cần " + GEM_COST + " ngọc\n|2|Cần " + Util.numberToMoney(GOLD_COST) + " vàng\n"
                + "|7|Thất bại -1 đá Hematite";
        if (player.inventory.getGem() < GEM_COST || player.inventory.gold < GOLD_COST) {
            String shortage = player.inventory.getGem() < GEM_COST
                    ? (GEM_COST - player.inventory.getGem()) + " ngọc xanh"
                    : Util.numberToMoney(GOLD_COST - player.inventory.gold) + " vàng";
            npc.createOtherMenu(player, ConstNpc.IGNORE_MENU, text + "\n|7|Còn thiếu " + shortage, "Đóng");
        } else {
            npc.createOtherMenu(player, ConstNpc.MENU_START_COMBINE, text,
                    "Nâng cấp\n" + Util.numberToMoney(GOLD_COST) + " vàng\n" + GEM_COST + " ngọc", "Từ chối");
        }
    }

    public static void nangCapSaoPhaLe(Player player) {
        CrystalCraft.craft(player, CRYSTAL_FIRST, 1, HEMATITE, 1416 - CRYSTAL_FIRST,
                0, GOLD_COST, GEM_COST, CHANCE, MATERIALS);
    }
}
