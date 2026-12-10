package nro.models.services;

import nro.models.item.ItemTime;
import nro.models.player.NPoint;
import nro.models.player.Player;
import nro.models.utils.Util;

/**
 *
 * @author By Mr Blue
 * 
 */

public class OpenPowerService {

    public static final int COST_SPEED_OPEN_LIMIT_POWER = 50000000;
    public static final int FIRST_KAIO_TIER = 5;
    private static final int OPEN_POWER_ICON = 3783;

    private static OpenPowerService i;

    private OpenPowerService() {

    }

    public static OpenPowerService gI() {
        if (i == null) {
            i = new OpenPowerService();
        }
        return i;
    }

    public String describeUpgrade(Player target) {
        return "Sức mạnh yêu cầu: " + Util.formatNumber(target.nPoint.getPowerLimit())
                + ". Giới hạn sau khi nâng: " + Util.formatNumber(target.nPoint.getPowerNextLimit()) + ".";
    }

    public boolean openPowerBasic(Player player, int firstTier, int tierLimit) {
        synchronized (player.nPoint) {
            if (!validateUpgrade(player, player, firstTier, tierLimit)) {
                return false;
            }
            if (player.itemTime.isOpenPower) {
                Service.gI().sendThongBao(player, "Bạn đang mở giới hạn sức mạnh.");
                return false;
            }
            player.itemTime.isOpenPower = true;
            player.itemTime.lastTimeOpenPower = System.currentTimeMillis();
            ItemTimeService.gI().sendAllItemTime(player);
            return true;
        }
    }

    public boolean openPowerSpeed(Player payer, Player target, int firstTier, int tierLimit) {
        synchronized (target.nPoint) {
            if (!validateUpgrade(payer, target, firstTier, tierLimit)) {
                return false;
            }
            if (payer.inventory.gold < COST_SPEED_OPEN_LIMIT_POWER) {
                long missing = COST_SPEED_OPEN_LIMIT_POWER - Math.max(0L, payer.inventory.gold);
                Service.gI().sendThongBao(payer, "Bạn không đủ vàng để mở, còn thiếu "
                        + Util.formatNumber(missing) + " vàng.");
                return false;
            }
            payer.inventory.gold -= COST_SPEED_OPEN_LIMIT_POWER;
            target.nPoint.limitPower++;
            if (target.itemTime.isOpenPower) {
                target.itemTime.isOpenPower = false;
                ItemTimeService.gI().removeItemTime(target, OPEN_POWER_ICON);
            }
            Service.gI().sendMoney(payer);
            notifyOpened(payer, target);
            return true;
        }
    }

    public void finishTimedOpenPower(Player player, ItemTime time) {
        NPoint points = player.nPoint;
        if (points == null) {
            return;
        }
        synchronized (points) {
            if (!time.isOpenPower || !Util.canDoWithTime(time.lastTimeOpenPower, ItemTime.TIME_OPEN_POWER)) {
                return;
            }
            time.isOpenPower = false;
            if (validateUpgrade(player, player, 0, NPoint.MAX_LIMIT)) {
                points.limitPower++;
                notifyOpened(player, player);
            }
        }
    }

    private boolean validateUpgrade(Player recipient, Player target, int firstTier, int tierLimit) {
        NPoint points = target.nPoint;
        if (points.limitPower >= NPoint.MAX_LIMIT) {
            Service.gI().sendThongBao(recipient, "Đã đạt giới hạn sức mạnh tối đa.");
            return false;
        }
        if (points.limitPower < firstTier || points.limitPower >= tierLimit) {
            String npc = points.limitPower < FIRST_KAIO_TIER ? "Quốc Vương" : "Tổ sư Kaio";
            Service.gI().sendThongBao(recipient, "Hãy gặp " + npc + " để nâng giới hạn ở bậc này.");
            return false;
        }
        if (!points.canOpenPower()) {
            String subject = target == recipient ? "Bạn" : "Đệ tử";
            Service.gI().sendThongBao(recipient, subject + " cần đạt "
                    + Util.formatNumber(points.getPowerLimit()) + " sức mạnh.");
            return false;
        }
        return true;
    }

    private void notifyOpened(Player recipient, Player target) {
        String subject = target == recipient ? "bạn" : "đệ tử";
        Service.gI().sendThongBao(recipient, "Đã nâng giới hạn sức mạnh của " + subject + " lên "
                + Util.formatNumber(target.nPoint.getPowerLimit()) + ".");
    }
}
