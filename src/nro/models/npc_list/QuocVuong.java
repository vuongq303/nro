package nro.models.npc_list;

import nro.models.consts.ConstNpc;
import nro.models.npc.Npc;
import nro.models.player.NPoint;
import nro.models.player.Player;
import nro.models.services.OpenPowerService;
import nro.models.services.Service;
import nro.models.utils.Util;

public class QuocVuong extends Npc {

    public QuocVuong(int mapId, int status, int cx, int cy, int tempId, int avartar) {
        super(mapId, status, cx, cy, tempId, avartar);
    }

    @Override
    public void openBaseMenu(Player player) {
        this.createOtherMenu(player, ConstNpc.BASE_MENU,
                "Con muốn nâng giới hạn sức mạnh cho bản thân hay đệ tử?",
                "Bản thân", "Đệ tử", "Từ chối");
    }

    @Override
    public void confirmMenu(Player player, int select) {
        if (!canOpenNpc(player)) {
            return;
        }
        if (player.idMark.isBaseMenu()) {
            switch (select) {
                case 0 -> showUpgrade(player, player);
                case 1 -> showUpgrade(player, player.pet);
            }
        } else if (player.idMark.getIndexMenu() == ConstNpc.OPEN_POWER_MYSEFT) {
            confirmUpgrade(player, player, select);
        } else if (player.idMark.getIndexMenu() == ConstNpc.OPEN_POWER_PET) {
            confirmUpgrade(player, player.pet, select);
        }
    }

    private void showUpgrade(Player player, Player target) {
        if (target == null) {
            Service.gI().sendThongBao(player, "Bạn chưa có đệ tử.");
            return;
        }
        int tier = target.nPoint.limitPower;
        if (tier >= NPoint.MAX_LIMIT) {
            this.createOtherMenu(player, ConstNpc.IGNORE_MENU, "Đã đạt giới hạn sức mạnh tối đa.", "Đóng");
            return;
        }
        if (tier >= OpenPowerService.FIRST_KAIO_TIER) {
            this.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                    "Hãy gặp Tổ sư Kaio để nâng giới hạn ở bậc này.", "Đóng");
            return;
        }
        String description = OpenPowerService.gI().describeUpgrade(target);
        String speed = "Nâng ngay\n" + Util.numberToMoney(OpenPowerService.COST_SPEED_OPEN_LIMIT_POWER) + " vàng";
        if (target == player) {
            this.createOtherMenu(player, ConstNpc.OPEN_POWER_MYSEFT, description,
                    "Nâng\ngiới hạn\nsức mạnh", speed, "Đóng");
        } else {
            this.createOtherMenu(player, ConstNpc.OPEN_POWER_PET, description, speed, "Đóng");
        }
    }

    private void confirmUpgrade(Player player, Player target, int select) {
        player.idMark.setIndexMenu(ConstNpc.IGNORE_MENU);
        if (target == null) {
            Service.gI().sendThongBao(player, "Bạn chưa có đệ tử.");
            return;
        }
        int tierLimit = OpenPowerService.FIRST_KAIO_TIER;
        if (target == player && select == 0) {
            OpenPowerService.gI().openPowerBasic(player, 0, tierLimit);
        } else if ((target == player && select == 1) || (target != player && select == 0)) {
            OpenPowerService.gI().openPowerSpeed(player, target, 0, tierLimit);
        }
    }
}
