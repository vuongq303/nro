package nro.models.services;

import java.sql.SQLException;
import nro.models.managers.GiftCodeManager;
import nro.models.map.service.NpcService;
import nro.models.player.Player;
import nro.models.utils.Logger;

public class GiftCodeService {
    private static final GiftCodeService INSTANCE = new GiftCodeService();

    public static GiftCodeService gI() {
        return INSTANCE;
    }

    public void giftCode(Player player, String code) {
        try {
            String reward = GiftCodeManager.gI().redeem(player, code);
            InventoryService.gI().sendItemBagSlots(player);
            Service.gI().sendMoney(player);
            NpcService.gI().createTutorial(player, 1139, reward);
        } catch (IllegalArgumentException e) {
            Service.gI().sendThongBao(player, e.getMessage());
        } catch (SQLException e) {
            Logger.logException(GiftCodeService.class, e);
            Service.gI().sendThongBao(player, "Chưa thể đổi giftcode. Vui lòng thử lại sau.");
        }
    }
}
