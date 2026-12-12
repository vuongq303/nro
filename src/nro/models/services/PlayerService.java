package nro.models.services;

import nro.models.daily_Giftcode.DailyGiftService;
import nro.models.data.LocalManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.util.Date;
import nro.models.Bot.AiMotion;
import nro.models.Bot.AiPlayerSession;
import nro.models.Bot.BotAttackplayer;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.player.Player;
import nro.models.network.Message;
import nro.models.server.Client;
import nro.models.services.EffectSkillService;
import nro.models.services.Service;
import nro.models.services.TaskService;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.server.Client;
import nro.models.services.EffectSkillService;
import nro.models.services.Service;
import nro.models.services.TaskService;
import nro.models.task.BadgesTaskService;
import nro.models.utils.Logger;
import nro.models.utils.Util;

/**
 *
 * @author By Mr Blue
 *
 */
public class PlayerService {

    private static PlayerService i;

    public PlayerService() {
    }

    public static PlayerService gI() {
        if (i == null) {
            i = new PlayerService();
        }
        return i;
    }

    public void sendTNSM(Player player, byte type, long param) {
        while (param > 0) {
            int amount = (int) Math.min(param, Integer.MAX_VALUE);
            Message msg = null;
            try {
                msg = new Message(-3);
                msg.writer().writeByte(type);
                msg.writer().writeInt(amount);
                player.sendMessage(msg);
            } catch (Exception e) {
                return;
            } finally {
                if (msg != null) {
                    msg.cleanup();
                }
            }
            param -= amount;
        }
    }

    public void sendMessageAllPlayer(Message msg) {
        for (Player pl : Client.gI().getPlayers()) {
            if (pl != null) {
                pl.sendMessage(msg);
            }
        }
        msg.cleanup();
    }

    public void sendMessageIgnore(Player plIgnore, Message msg) {
        for (Player pl : Client.gI().getPlayers()) {
            if (pl != null && !pl.equals(plIgnore)) {
                pl.sendMessage(msg);
            }
        }
        msg.cleanup();
    }

    public void sendInfoHp(Player player) {
        Message msg;
        try {
            msg = Service.gI().messageSubCommand((byte) 5);
            msg.writer().writeInt(player.nPoint.hp);
            player.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            Logger.logException(PlayerService.class, e);
        }
    }

    public void sendInfoMp(Player player) {
        Message msg;
        try {
            msg = Service.gI().messageSubCommand((byte) 6);
            msg.writer().writeInt(player.nPoint.mp);
            player.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            Logger.logException(PlayerService.class, e);
        }
    }

    public void sendInfoHpMp(Player player) {
        if (player.nPoint == null) {
            return;
        }
        sendInfoHp(player);
        sendInfoMp(player);
    }

    public void hoiPhuc(Player player, long hp, long mp) {
        if (!player.isDie()) {
            player.nPoint.addHp(hp);
            player.nPoint.addMp(mp);
            Service.gI().Send_Info_NV(player);
            if (!player.isPet && !player.isNewPet) {
                PlayerService.gI().sendInfoHpMp(player);
            }
        }
    }

    public void sendInfoHpMpMoney(Player player) {
        if (player == null || !player.isPl()) {
            return;
        }
        Message msg;
        try {
            msg = Service.gI().messageSubCommand((byte) 4);
            try {
                if (player.getSession().version >= 214) {
                    msg.writer().writeLong(player.inventory.gold);
                } else {
                    msg.writer().writeInt((int) player.inventory.gold);
                }
            } catch (Exception e) {
                msg.writer().writeInt((int) player.inventory.gold);
            }
            msg.writer().writeInt(player.inventory.gem);//luong
            msg.writer().writeInt(player.nPoint.hp);//chp
            msg.writer().writeInt(player.nPoint.mp);//cmp
            msg.writer().writeInt(player.inventory.ruby);//ruby
            player.sendMessage(msg);
        } catch (Exception e) {
            Logger.logException(PlayerService.class, e);
        }
    }

    public void playerMove(Player player, int x, int y) {
        playerMove(player, x, y, AiMotion.LEGACY, 0);
    }

    public void playerMove(Player player, int x, int y, byte motion, int intervalMs) {
        var marker = player.idMark;
        if (marker == null) {
            return;
        }
        Zone zone;
        synchronized (marker) {
            zone = player.zone;
            if (zone == null || player.beforeDispose || player.isDie()) {
                return;
            }
            if (player.effectSkill.isCharging) {
                EffectSkillService.gI().stopCharge(player);
            }
            if (player.effectSkill.useTroi) {
                EffectSkillService.gI().removeUseTroi(player);
            }

            Map map = zone.map;
            if (!player.isBoss && !player.isPet && MapService.gI().isMapBlackBallWar(map.mapId)) {
                boolean nearBorder = x < 24 || x > map.mapWidth - 24 || y < 0 || y > map.mapHeight - 24;
                if ((nearBorder && !map.hasWaypointAt(x, y)) || map.yPhysicInTop(x, y) >= map.mapHeight - 24) {
                    ChangeMapService.gI().changeMap(player, 21 + player.gender, 0, 200, 336);
                    return;
                }
            }
            boolean realPlayer = player.isPl();
            boolean animatedAi = realPlayer && motion >= AiMotion.WALK && motion <= AiMotion.FLY
                    && player.getSession() instanceof AiPlayerSession;
            if (!map.isPlayablePosition(x, y)) {
                Map.Position recovered = map.recoverPosition(x, y);
                x = recovered.x();
                y = recovered.y();
                if (realPlayer) {
                    Service.gI().resetPoint(player, x, y);
                }
                // Native corrections reset the observer's interpolation buffer.
                animatedAi = false;
            }
            if ((!realPlayer || animatedAi) && x == player.location.x && y == player.location.y) {
                return;
            }
            boolean inAir = realPlayer && map.isEmptyTile(x, y);
            boolean flying = inAir && (!animatedAi || motion == AiMotion.FLY || motion == AiMotion.WALK);
            boolean spendsFlightKi = flying && player.getMount() == -1;
            int flightCost = spendsFlightKi
                    ? player.nPoint.mpg / (100 * (player.effectSkill.isMonkey ? 2 : 1)) : 0;
            if (animatedAi && spendsFlightKi && flightCost > player.nPoint.mp) {
                return;
            }
            player.location.x = x;
            player.location.y = y;
            player.location.lastTimeplayerMove = System.currentTimeMillis();
            if (realPlayer) {
                player.isFly = flying;
                if (spendsFlightKi) {
                    if (animatedAi) {
                        player.nPoint.addMp(-flightCost);
                    } else {
                        hoiPhuc(player, 0, -flightCost);
                    }
                }
            }
            byte displayMotion = animatedAi ? (motion == AiMotion.WALK && inAir ? AiMotion.FLY : motion) : AiMotion.LEGACY;
            MapService.gI().sendPlayerMove(player, displayMotion, intervalMs);
        }
        if (player.zone == zone && !player.beforeDispose) {
            var pet = player.pet;
            if (pet != null) {
                pet.followMaster();
            }
            var newPet = player.newPet;
            if (newPet != null) {
                newPet.followMaster();
            }
        }
        if (player.zone == zone && !player.beforeDispose) {
            TaskService.gI().checkDoneTaskGoToMap(player, zone);
        }
    }

    public void sendCurrentStamina(Player player) {
        Message msg;
        try {
            msg = new Message(-68);
            msg.writer().writeShort(player.nPoint.stamina);
            player.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            Logger.logException(PlayerService.class, e);
        }
    }

    public void sendMaxStamina(Player player) {
        Message msg;
        try {
            msg = new Message(-69);
            msg.writer().writeShort(player.nPoint.maxStamina);
            player.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            Logger.logException(PlayerService.class, e);
        }
    }

    public void changeAndSendTypePK(Player player, int type) {
        changeTypePK(player, type);
        sendTypePk(player);
    }

    public void changeTypePK(Player player, int type) {
        player.typePk = (byte) type;
    }

    public void sendTypePk(Player player) {
        Message msg;
        try {
            msg = Service.gI().messageSubCommand((byte) 35);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeByte(player.typePk);
            Service.gI().sendMessAllPlayerInMap(player, msg);
            msg.cleanup();
        } catch (Exception e) {
        }
    }

    public void banPlayer(Player playerBaned) {
        try {
            LocalManager.executeUpdate("update account set ban = 0 where id = ? and username = ?",
                    playerBaned.getSession().userId, playerBaned.getSession().uu);
        } catch (Exception e) {
        }
        Service.gI().sendThongBao(playerBaned,
                "Tài khoản của bạn đã bị khóa\nGame sẽ mất kết nối sau 5 giây...");
        playerBaned.idMark.setLastTimeBan(System.currentTimeMillis());
        playerBaned.idMark.setBan(true);
    }

    private static final int COST_GOLD_HOI_SINH = 20_000;
    private static final int COST_GEM_HOI_SINH = 1;
    private static final int COST_GOLD_HOI_SINH_NRSD = 50_000;

    public void hoiSinh(Player player) {
        if (player.isDie() && player.zone != null && player.zone.map.mapId != 51) {
            if (Util.canDoWithTime(player.lastTimeRevived, 1500)) {
                boolean canHs = false;
                if (MapService.gI().isMapBlackBallWar(player.zone.map.mapId)) {
                    if (player.inventory.gold >= COST_GOLD_HOI_SINH_NRSD) {
                        player.inventory.gold -= COST_GOLD_HOI_SINH_NRSD;
                        canHs = true;
                    } else {
                        Service.gI().sendThongBao(player, "Không đủ vàng để thực hiện, còn thiếu "
                                + Util.numberToMoney(COST_GOLD_HOI_SINH_NRSD - player.inventory.gold) + " vàng");
                        return;
                    }
                } else {
                    if (player.inventory.gem >= COST_GEM_HOI_SINH) {
                        player.inventory.gem -= COST_GEM_HOI_SINH;
                        canHs = true;
                    } else {
                        Service.gI().sendThongBao(player, "Không đủ ngọc để thực hiện, còn thiếu "
                                + Util.numberToMoney(COST_GEM_HOI_SINH - player.inventory.gem) + " ngọc");
                        return;
                    }
                }
                if (canHs) {
                    Service.gI().sendMoney(player);
                    Service.gI().hsChar(player, player.nPoint.hpMax, player.nPoint.mpMax);
                    player.powerReduced = false;
                }
            }
        }
    }

    public void hoiSinhMaBu(Player player) {
        if (player.isDie()) {
            boolean canHs = false;
            if (MapService.gI().isMapMaBu(player.zone.map.mapId)) {
                if (player.inventory.gold >= COST_GOLD_HOI_SINH_NRSD) {
                    player.inventory.gold -= COST_GOLD_HOI_SINH_NRSD;
                    canHs = true;
                } else {
                    Service.gI().sendThongBao(player, "Không đủ vàng để thực hiện, còn thiếu " + Util.numberToMoney(COST_GOLD_HOI_SINH_NRSD
                            - player.inventory.gold) + " vàng");
                    return;
                }
            } else {
                if (player.inventory.gold >= COST_GOLD_HOI_SINH) {
                    player.inventory.gold -= COST_GOLD_HOI_SINH;
                    canHs = true;
                } else {
                    Service.gI().sendThongBao(player, "Không đủ vàng để thực hiện, còn thiếu " + Util.numberToMoney(COST_GOLD_HOI_SINH
                            - player.inventory.gold) + " vàng");
                    return;
                }
            }
            if (canHs) {
                Service.gI().sendMoney(player);
                Service.gI().hsChar(player, player.nPoint.hpMax, player.nPoint.mpMax);
            }
        }
    }

    public void dailyLogin(Player player) {
        if (Util.compareDay(Date.from(Instant.now()), player.firstTimeLogin)) {
            player.firstTimeLogin = Date.from(Instant.now());
            BadgesTaskService.createAndResetTask(player);
            DailyGiftService.addAndReset(player);
            player.event.luotNhanNgocMienPhi = 1;
            player.event.luotNhanCapsuleBang = 1;
            player.lastCheckIn = null;
            LocalDate VIP_SEASON_END_DATE_FOR_CURRENT_YEAR = LocalDate.of(LocalDate.now().getYear(), Month.JULY, 5);
            LocalDate currentDate = LocalDate.now();
            if (currentDate.isAfter(VIP_SEASON_END_DATE_FOR_CURRENT_YEAR)) {
                if (player.vipPurchaseCount != 0) {
                    player.vipPurchaseCount = 0;
                 //   System.out.println("DEBUG: VIP của người chơi " + player.name + " đã được reset do mùa VIP kết thúc.");
                    player.vip = 0;
                    player.timevip = 0L;
                    player.vipPurchaseCount = 0;
                }
            }
        }
    }
}
