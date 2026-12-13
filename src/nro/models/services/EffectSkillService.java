package nro.models.services;

import nro.models.Bot.AiPlayerSession;
import java.io.IOException;
import nro.models.mob.Mob;
import nro.models.player.Player;
import nro.models.skill.Skill;
import nro.models.network.Message;
import nro.models.consts.ConstPlayer;
import nro.models.map.service.MapService;
import nro.models.utils.SkillUtil;
import java.util.List;
import nro.models.utils.Util;
import nro.models.map.MaBuHold;
import nro.models.player.EffectSkill;
import nro.models.player.NewSkill;
import nro.models.utils.Logger;

/**
 *
 * @author By Mr Blue
 * 
 */

public class EffectSkillService {

    public static final byte TURN_ON_EFFECT = 1;
    public static final byte TURN_OFF_EFFECT = 0;
    public static final byte TURN_OFF_ALL_EFFECT = 2;

    public static final byte HOLD_EFFECT = 32;
    public static final byte SHIELD_EFFECT = 33;
    public static final byte HUYT_SAO_EFFECT = 39;
    public static final byte BLIND_EFFECT = 40;
    public static final byte SLEEP_EFFECT = 41;
    public static final byte STONE_EFFECT = 42;

    private static final byte CROWD_CONTROL_STATUS = -48;
    private static final int CROWD_CONTROL_FORMAT = 1;

    private static final EffectSkillService INSTANCE = new EffectSkillService();

    private EffectSkillService() {

    }

    public static EffectSkillService gI() {
        return INSTANCE;
    }

    public void sendCrowdControlStatus(Player player) {
        if (player == null || !player.isPl() || player.beforeDispose || player.getSession() == null) {
            return;
        }
        EffectSkill effect = player.effectSkill;
        if (effect == null) {
            return;
        }
        synchronized (effect) {
            Message msg = new Message(CROWD_CONTROL_STATUS);
            try {
                msg.writer().writeByte(CROWD_CONTROL_FORMAT);
                int[] effects = player.nPoint != null && player.nPoint.hp > 0
                        ? activeCrowdControl(effect, System.currentTimeMillis()) : new int[0];
                int count = 0;
                for (int remaining : effects) {
                    if (remaining != 0) {
                        count++;
                    }
                }
                msg.writer().writeByte(count);
                for (int i = 0; i < effects.length; i++) {
                    if (effects[i] != 0) {
                        msg.writer().writeByte(i + 1);
                        msg.writer().writeInt(effects[i]);
                    }
                }
                player.sendMessage(msg);
            } catch (IOException ex) {
                Logger.logException(EffectSkillService.class, ex);
            } finally {
                msg.cleanup();
            }
        }
    }

    private static int[] activeCrowdControl(EffectSkill effect, long now) {
        // Effect IDs are the 1-based positions in this array and are part of packet -48.
        return new int[]{
            remainingTime(effect.isStun, effect.lastTimeStartStun, effect.timeStun, now),
            remainingTime(effect.isBlindDCTT, effect.lastTimeBlindDCTT, effect.timeBlindDCTT, now),
            remainingTime(effect.isThoiMien, effect.lastTimeThoiMien, effect.timeThoiMien, now),
            remainingTime(effect.anTroi, effect.lastTimeAnTroi, effect.timeAnTroi, now),
            remainingTime(effect.isStone, effect.lastTimeStone, effect.timeStone, now),
            remainingTime(effect.isBinh, effect.lastTimeUpBinh, effect.timeBinh, now),
            effect.isMabuHold ? -1 : 0,
            remainingTime(effect.isUseSkillMonkey, effect.lastTimeUseSkillMonkey, effect.timeUseSkillMonkey, now)
        };
    }

    private static int remainingTime(boolean active, long start, int duration, long now) {
        return active ? (int) Math.max(0L, duration - Math.max(0L, now - start)) : 0;
    }

    public void sendEffectUseSkill(Player player, byte skillId) {
        Skill skill = SkillUtil.getSkillbyId(player, skillId);
        Message msg;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(8);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(skill.skillId);
            Service.gI().sendMessAnotherNotMeInMap(player, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void sendEffectPlayer(Player plUseSkill, Player plTarget, byte toggle, byte effect) {
        Message msg;
        try {
            msg = new Message(-124);
            msg.writer().writeByte(toggle); //0: hủy hiệu ứng, 1: bắt đầu hiệu ứng
            msg.writer().writeByte(0); //0: vào phần phayer, 1: vào phần mob
            if (toggle == TURN_OFF_ALL_EFFECT) {
                msg.writer().writeInt((int) plTarget.id);
            } else {
                msg.writer().writeByte(effect); //loại hiệu ứng
                msg.writer().writeInt((int) plTarget.id); //id player dính effect
                msg.writer().writeInt((int) plUseSkill.id); //id player dùng skill
            }
            Service.gI().sendMessAllPlayerInMap(plUseSkill, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void sendEffectMob(Player plUseSkill, Mob mobTarget, byte toggle, byte effect) {
        Message msg;
        try {
            msg = new Message(-124);
            msg.writer().writeByte(toggle); //0: hủy hiệu ứng, 1: bắt đầu hiệu ứng
            msg.writer().writeByte(1); //0: vào phần phayer, 1: vào phần mob
            msg.writer().writeByte(effect); //loại hiệu ứng
            msg.writer().writeByte(mobTarget.id); //id mob dính effect
            msg.writer().writeInt((int) plUseSkill.id); //id player dùng skill
            Service.gI().sendMessAllPlayerInMap(mobTarget.zone, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public synchronized void removeUseTroi(Player player) {
        EffectSkill effect = player.effectSkill;
        if (effect == null || !effect.useTroi) {
            return;
        }
        Mob mob = effect.mobAnTroi;
        Player target = effect.plAnTroi;
        effect.useTroi = false;
        effect.mobAnTroi = null;
        effect.plAnTroi = null;

        if (mob != null && mob.effectSkill != null) {
            mob.effectSkill.removeAnTroi();
        }
        EffectSkill targetEffect = target == null ? null : target.effectSkill;
        if (targetEffect != null && targetEffect.anTroi && targetEffect.plTroi == player) {
            clearIncomingHold(target, targetEffect);
        }
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, HOLD_EFFECT);
    }

    private void clearIncomingHold(Player player, EffectSkill effect) {
        effect.anTroi = false;
        effect.plTroi = null;
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, HOLD_EFFECT);
        sendCrowdControlStatus(player);
    }

    private void removeIncomingHold(Player player, EffectSkill effect) {
        Player source = effect.plTroi;
        EffectSkill sourceEffect = source == null ? null : source.effectSkill;
        if (sourceEffect != null && sourceEffect.useTroi && sourceEffect.plAnTroi == player) {
            removeUseTroi(source);
        } else {
            clearIncomingHold(player, effect);
        }
    }

    public synchronized void removePlayerHolds(Player player) {
        EffectSkill effect = player.effectSkill;
        if (effect != null) {
            removeUseTroi(player);
            if (effect.anTroi) {
                removeIncomingHold(player, effect);
            }
        }
    }

    public synchronized void updatePlayerHolds(Player player) {
        EffectSkill effect = player.effectSkill;
        if (effect == null) {
            return;
        }
        Player source = effect.plTroi;
        if (effect.anTroi && (Util.canDoWithTime(effect.lastTimeAnTroi, effect.timeAnTroi)
                || source == null || source.beforeDispose || source.zone != player.zone
                || !SkillService.canAffectVillageTarget(source, player))) {
            removeIncomingHold(player, effect);
        }
        if (effect.useTroi && (Util.canDoWithTime(effect.lastTimeTroi, effect.timeTroi)
                || effect.plAnTroi != null && (effect.plAnTroi.isDie()
                        || !SkillService.canAffectVillageTarget(player, effect.plAnTroi))
                || effect.isHaveEffectSkill())) {
            removeUseTroi(player);
        }
    }

    public synchronized void startPlayerHold(Player player, Player target, Mob mob, int duration) {
        EffectSkill effect = player.effectSkill;
        if (effect == null || player.beforeDispose || (target != null && !SkillService.canAffectVillageTarget(player, target))) {
            return;
        }
        removeUseTroi(player);
        EffectSkill targetEffect = target == null ? null : target.effectSkill;
        if (targetEffect != null && !target.beforeDispose && target.zone == player.zone
                && targetEffect.anTroi) {
            removeIncomingHold(target, targetEffect);
        }

        long startedAt = System.currentTimeMillis();
        effect.lastTimeTroi = startedAt;
        effect.timeTroi = duration;
        if (targetEffect != null && !target.beforeDispose && target.zone == player.zone) {
            effect.plAnTroi = target;
            targetEffect.plTroi = player;
            targetEffect.lastTimeAnTroi = startedAt;
            targetEffect.timeAnTroi = duration;
            targetEffect.anTroi = true;
            sendEffectPlayer(player, target, TURN_ON_EFFECT, HOLD_EFFECT);
            sendCrowdControlStatus(target);
        }
        if (mob != null && mob.effectSkill != null && mob.zone == player.zone) {
            effect.mobAnTroi = mob;
            mob.effectSkill.setTroi(startedAt, duration);
            sendEffectMob(player, mob, TURN_ON_EFFECT, HOLD_EFFECT);
        }
        effect.useTroi = true;
    }

    public void setThoiMien(Player player, long lastTimeThoiMien, int timeThoiMien) {
        player.effectSkill.lastTimeThoiMien = lastTimeThoiMien;
        player.effectSkill.timeThoiMien = timeThoiMien;
        player.effectSkill.isThoiMien = true;
        sendCrowdControlStatus(player);
    }

    public void removeThoiMien(Player player) {
        player.effectSkill.isThoiMien = false;
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, SLEEP_EFFECT);
        sendCrowdControlStatus(player);
    }

    public void startStun(Player player, long lastTimeStartBlind, int timeBlind) {
        player.effectSkill.lastTimeStartStun = lastTimeStartBlind;
        player.effectSkill.timeStun = timeBlind;
        player.effectSkill.isStun = true;
        sendEffectPlayer(player, player, TURN_ON_EFFECT, BLIND_EFFECT);
        sendCrowdControlStatus(player);
    }

    public void removeStun(Player player) {
        player.effectSkill.isStun = false;
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, BLIND_EFFECT);
        sendCrowdControlStatus(player);
    }

    public void setSocola(Player player, long lastTimeSocola, int timeSocola) {
        player.effectSkill.lastTimeSocola = lastTimeSocola;
        player.effectSkill.timeSocola = timeSocola;
        player.effectSkill.isSocola = true;
        player.effectSkill.countPem1hp = 0;
    }

    public void removeSocola(Player player) {
        player.effectSkill.isSocola = false;
        Service.gI().Send_Caitrang(player);
    }

    public void sendMobToSocola(Player player, Mob mob, int timeSocola) {
        Message msg;
        try {
            msg = new Message(-112);
            msg.writer().writeByte(1);
            msg.writer().writeByte(mob.id); //mob id
            msg.writer().writeShort(4133); //icon socola
            Service.gI().sendMessAllPlayerInMap(player, msg);
            msg.cleanup();
            mob.effectSkill.setSocola(System.currentTimeMillis(), timeSocola);
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void setBlindDCTT(Player player, long lastTimeDCTT, int timeBlindDCTT) {
        player.effectSkill.lastTimeBlindDCTT = lastTimeDCTT;
        player.effectSkill.timeBlindDCTT = timeBlindDCTT;
        player.effectSkill.isBlindDCTT = true;
        sendCrowdControlStatus(player);
    }

    public void removeBlindDCTT(Player player) {
        player.effectSkill.isBlindDCTT = false;
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, BLIND_EFFECT);
        sendCrowdControlStatus(player);
    }

    public void setStartHuytSao(Player player, int tiLeHP, int duration) {
        player.effectSkill.tiLeHPHuytSao = tiLeHP;
        player.effectSkill.lastTimeHuytSao = System.currentTimeMillis();
        player.effectSkill.timeHuytSao = duration;
    }

    public void removeHuytSao(Player player) {
        player.effectSkill.tiLeHPHuytSao = 0;
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, HUYT_SAO_EFFECT);
        Service.gI().point(player);
        Service.gI().Send_Info_NV(player);
    }

    public void startUseSkillMonkey(Player player) {
        sendEffectMonkey(player);
        if (player.isBoss) {
            setIsMonkey(player);
            return;
        }
        Service.gI().sendSpeedPlayer(player, 0);
        player.effectSkill.timeUseSkillMonkey = 1500;
        player.effectSkill.lastTimeUseSkillMonkey = System.currentTimeMillis();
        player.effectSkill.isUseSkillMonkey = true;
        sendCrowdControlStatus(player);
    }

    public void finishUseMonkey(Player player) {
        if (player.effectSkill != null) {
            player.effectSkill.isUseSkillMonkey = false;
            sendCrowdControlStatus(player);
            Service.gI().sendSpeedPlayer(player, -1);
            if (!player.isDie()) {
                setIsMonkey(player);
            }
        }
    }

    public void setIsMonkey(Player player) {
        EffectSkillService.gI().sendEffectMonkey(player);
        Skill skill = player.playerSkill.skillSelect;
        int timeMonkey = skill.effectDuration(SkillUtil.getTimeMonkey(skill.point));
        if (player.setClothes.cadic == 5) {
            timeMonkey *= 5;
        }
        player.effectSkill.isMonkey = true;
        player.effectSkill.timeMonkey = timeMonkey;
        player.effectSkill.lastTimeUpMonkey = System.currentTimeMillis();
        player.effectSkill.levelMonkey = (byte) player.playerSkill.skillSelect.point;
        player.nPoint.setHp(((int) player.nPoint.hp * 2));
        Service.gI().Send_Caitrang(player);
        if (!player.isPet) {
            PlayerService.gI().sendInfoHpMp(player);
        }
        Service.gI().point(player);
        Service.gI().Send_Info_NV(player);
        Service.gI().sendInfoPlayerEatPea(player);
    }

    public void monkeyDown(Player player) {
        player.effectSkill.isMonkey = false;
        player.effectSkill.levelMonkey = 0;
        if (player.nPoint.hp > player.nPoint.hpMax) {
            player.nPoint.setHp(player.nPoint.hpMax);
        }
        sendEffectEndCharge(player);
        sendEffectMonkey(player);
        Service.gI().setNotMonkey(player);
        Service.gI().Send_Caitrang(player);
        Service.gI().point(player);
        PlayerService.gI().sendInfoHpMp(player);
        Service.gI().Send_Info_NV(player);
        Service.gI().sendInfoPlayerEatPea(player);
    }

    public void setIntrinsic(Player player, int skillId, int cooldown, long lastTimeUseSkill) {
        player.effectSkill.isIntrinsic = true;
        player.effectSkill.skillID = skillId;
        player.effectSkill.cooldown = cooldown;
        player.effectSkill.lastTimeUseSkill = lastTimeUseSkill;
    }

    public void releaseCooldownSkillByIntrinsic(Player player) {
        player.effectSkill.isIntrinsic = false;
        Skill skill = SkillUtil.getSkillbyId(player, player.effectSkill.skillID);
        Service.gI().releaseCooldownSkill(player, skill);
    }

    public void setIsBinh(Player plAtt, Player player, int time) {
        if (player.effectSkill != null) {
            int typeBinh = plAtt.newSkill.typeItem;
            player.effectSkill.typeBinh = typeBinh;
            player.effectSkill.timeBinh = time;
            player.effectSkill.playerUseMafuba = plAtt;
            player.effectSkill.lastTimeUpBinh = System.currentTimeMillis();
            player.effectSkill.isBinh = true;
            sendCrowdControlStatus(player);
            ItemTimeService.gI().sendItemTime(player, typeBinh == 0 ? 11175 : 11166, time / 1000);
            Service.gI().Send_Caitrang(player);
        }
    }

    public void BinhDown(Player player) {
        if (player.effectSkill != null) {
            player.effectSkill.isBinh = false;
            sendCrowdControlStatus(player);
            Service.gI().Send_Caitrang(player);
        }
    }

    public void setIsHalloween(Player player, int outFit, int time) {
        if (player.effectSkill != null) {
            player.effectSkill.isHalloween = true;
            player.effectSkill.idOutfitHalloween = outFit != -1 ? outFit : Util.nextInt(5);
            player.effectSkill.timeHalloween = time;
            player.effectSkill.lastTimeHalloween = System.currentTimeMillis();
            ItemTimeService.gI().sendItemTime(player, 5101, time / 1000);
            Service.gI().Send_Caitrang(player);
        }
    }

    public void removeHalloween(Player player) {
        if (player.effectSkill != null) {
            player.effectSkill.isHalloween = false;
            Service.gI().Send_Caitrang(player);
        }
    }

    public void startUseMafuba(Player player, int time) {
        if (player.effectSkill != null) {
            player.effectSkill.timeUseMafuba = time;
            player.effectSkill.lastTimeUseMafuba = System.currentTimeMillis();
            player.effectSkill.isUseMafuba = true;
        }
    }

    public void finishUseMafuba(Player player) {
        EffectSkill effect = player.effectSkill;
        NewSkill cast = player.newSkill;
        if (effect == null || cast == null) {
            return;
        }
        synchronized (cast) {
            if (!effect.isUseMafuba) {
                return;
            }
            effect.isUseMafuba = false;
            try {
                if (player.beforeDispose || player.location == null || player.isDie()
                        || !cast.isCastInCurrentZone()) {
                    return;
                }
                int duration = 11000 * (cast.typeItem == 0 ? 1 : 2);
                int x = player.location.x + (cast.dir == -1 ? -75 : 75);
                int y = player.location.y;
                boolean moveTargets = !MapService.gI().isMapBlackBallWar(player.zone.map.mapId);
                for (Player playerMap : cast.playersTaget) {
                    if (playerMap.zone != player.zone || playerMap.beforeDispose || playerMap.location == null || playerMap.isDie()
                            || !SkillService.canAffectVillageTarget(player, playerMap)
                            || (player.getSession() instanceof AiPlayerSession || playerMap.getSession() instanceof AiPlayerSession)
                            && !SkillService.gI().canAttackPlayer(player, playerMap)) {
                        continue;
                    }
                    setIsBinh(player, playerMap, duration);
                    if (moveTargets) {
                        Service.gI().setPos(playerMap, x, y);
                    }
                }
                for (Mob mobMap : cast.mobsTaget) {
                    if (mobMap.zone == player.zone && !mobMap.isDie()) {
                        mobMap.effectSkill.setBinh(player, System.currentTimeMillis(), 11000 * (effect.typeBinh == 0 ? 1 : 2));
                    }
                }
            } finally {
                cast.playersTaget.clear();
                cast.mobsTaget.clear();
            }
        }
    }

    public void setIsStone(Player player, int time) {
        if (MapService.gI().isMapMaBu(player.zone.map.mapId)) {
            player.nPoint.hp /= 2;
            PlayerService.gI().sendInfoHp(player);
            Service.gI().Send_Info_NV(player);
        }
        player.effectSkill.timeStone = time;
        player.effectSkill.lastTimeStone = System.currentTimeMillis();
        player.effectSkill.isStone = true;
        sendCrowdControlStatus(player);
        ItemTimeService.gI().sendItemTime(player, 4392, time / 1000);
        Service.gI().Send_Caitrang(player);
        EffectSkillService.gI().sendEffectPlayer(player, player, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.STONE_EFFECT);
    }

    public void removeStone(Player player) {
        player.effectSkill.isStone = false;
        sendCrowdControlStatus(player);
        Service.gI().Send_Caitrang(player);
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, STONE_EFFECT);
    }

    public void setIsLamCham(Player player, int time) {
        player.nPoint.speed = 1;
        Service.gI().point(player);
        Service.gI().sendSpeedPlayer(player, -1);
        player.effectSkill.isLamCham = true;
        player.effectSkill.timeLamCham = time;
        player.effectSkill.lastTimeLamCham = System.currentTimeMillis();
    }

    public void removeLamCham(Player player) {
        player.nPoint.speed = 8;
        Service.gI().point(player);
        Service.gI().sendSpeedPlayer(player, -1);
        Service.gI().chat(player, "Nhẹ lại rồi!");
        player.effectSkill.isLamCham = false;
    }

    public void setIsTanHinh(Player player, int time) {
        Service.gI().setPos2(player, player.location.x, 10000);
        player.effectSkill.isTanHinh = true;
        player.effectSkill.timeTanHinh = time;
        player.effectSkill.lastTimeTanHinh = System.currentTimeMillis();
    }

    public void removeTanHinh(Player player) {
        Service.gI().setPos2(player, player.location.x, player.location.y);
        player.effectSkill.isTanHinh = false;
    }

    public void setDameBuff(Player player, int time, int tiLe) {
        player.effectSkill.isDameBuff = true;
        player.effectSkill.timeDameBuff = time;
        player.effectSkill.tileDameBuff = tiLe;
        player.effectSkill.lastTimeDameBuff = System.currentTimeMillis();
    }

    public void removeDameBuff(Player player) {
        player.effectSkill.isDameBuff = false;
    }

    public void setMabuHold(Player player, MaBuHold MabuHold) {
        short x = (short) MabuHold.x;
        short y = (short) MabuHold.y;
        player.maBuHold = MabuHold;
        player.precentMabuHold = 0;
        PlayerService.gI().changeAndSendTypePK(player, ConstPlayer.PK_ALL);
        Service.gI().sendMabuHold(player, 1, x, y);
        player.effectSkill.isMabuHold = true;
        sendCrowdControlStatus(player);
    }

    public void removeMabuHold(Player player) {
        player.maBuHold = null;
        player.precentMabuHold = 0;
        PlayerService.gI().changeAndSendTypePK(player, ConstPlayer.NON_PK);
        Service.gI().sendMabuHold(player, 0, (short) player.location.x, (short) 312);
        player.effectSkill.isMabuHold = false;
        sendCrowdControlStatus(player);
    }

    public void setPKCommeson(Player player, int time) {
        player.effectSkill.isPKCommeson = true;
        player.effectSkill.timePKCommeson = time;
        player.effectSkill.lastTimePKCommeson = System.currentTimeMillis();
        ItemTimeService.gI().sendItemTime(player, 2295, time / 1000);
    }

    public void removePKCommeson(Player player) {
        player.effectSkill.isPKCommeson = false;
        ItemTimeService.gI().sendItemTime(player, 2295, 0);
    }

    public void setPKSTT(Player player, int time) {
        player.effectSkill.isPKSTT = true;
        player.effectSkill.timePKSTT = time;
        player.effectSkill.lastTimePKSTT = System.currentTimeMillis();
        ItemTimeService.gI().sendItemTime(player, 2295, time / 1000);
    }

    public void removePKSTT(Player player) {
        player.effectSkill.isPKSTT = false;
        ItemTimeService.gI().sendItemTime(player, 2295, 0);
    }

    public void setChibi(Player player, int time) {
        player.effectSkill.isChibi = true;
        player.effectSkill.timeChibi = time;
        player.typeChibi = Util.nextInt(0, 3);
        if (player.typeChibi == 3) {
            player.nPoint.calPoint();
            player.nPoint.setHp((int) player.nPoint.hpMax);
            Service.gI().point(player);
            Service.gI().Send_Info_NV(player);
        }
        player.effectSkill.lastTimeChibi = System.currentTimeMillis();
        ItemTimeService.gI().sendItemTime(player, 433, time / 1000);
        Service.gI().sendChibi(player);
        Service.gI().sendHaveChibiFollowToAllMap(player);
    }

    public void removeChibi(Player player) {
        player.effectSkill.isChibi = false;
        player.typeChibi = -1;
        ItemTimeService.gI().sendItemTime(player, 433, 0);
        Service.gI().sendChibi(player);
        Service.gI().sendHaveChibiFollowToAllMap(player);
    }

    //**************************************************************************
    //Tái tạo năng lượng *******************************************************
    public void startCharge(Player player) {
        if (!player.effectSkill.isCharging) {
            Skill charge = player.playerSkill.skillSelect;
            player.effectSkill.chargeRecoveryPercent = charge.effectPercent(SkillUtil.getPercentCharge(charge.point));
            player.effectSkill.isCharging = true;
            sendEffectCharge(player);
        }
    }

    public void stopCharge(Player player) {
        player.effectSkill.countCharging = 0;
        player.effectSkill.isCharging = false;;
        sendEffectStopCharge(player);

    }

    public void setStartShield(Player player) {
        player.effectSkill.isShielding = true;
        player.effectSkill.lastTimeShieldUp = System.currentTimeMillis();
        Skill shield = player.playerSkill.skillSelect;
        player.effectSkill.timeShield = shield.effectDuration(SkillUtil.getTimeShield(shield.point));
    }

    public void removeShield(Player player) {
        player.effectSkill.isShielding = false;
        sendEffectPlayer(player, player, TURN_OFF_EFFECT, SHIELD_EFFECT);
    }

    public void breakShield(Player player) {
        removeShield(player);
        Service.gI().sendThongBao(player, "Khiên năng lượng đã bị vỡ!");
        ItemTimeService.gI().removeItemTime(player, 3784);
    }

    public void sendEffectBlindThaiDuongHaSan(Player plUseSkill, List<Player> players, List<Mob> mobs, int timeStun) {
        Message msg;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(0);
            msg.writer().writeInt((int) plUseSkill.id);
            msg.writer().writeShort(plUseSkill.playerSkill.skillSelect.skillId);
            msg.writer().writeByte(mobs.size());
            for (Mob mob : mobs) {
                msg.writer().writeByte(mob.id);
                msg.writer().writeByte(timeStun / 1000);
            }
            msg.writer().writeByte(players.size());
            for (Player pl : players) {
                msg.writer().writeInt((int) pl.id);
                msg.writer().writeByte(timeStun / 1000);
            }
            Service.gI().sendMessAllPlayerInMap(plUseSkill, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void sendEffectStartCharge(Player player) {
        Skill skill = SkillUtil.getSkillbyId(player, Skill.TAI_TAO_NANG_LUONG);
        Message msg;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(6);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(skill.skillId);
            Service.gI().sendMessAllPlayerInMap(player, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void sendEffectCharge(Player player) {
        Skill skill = SkillUtil.getSkillbyId(player, Skill.TAI_TAO_NANG_LUONG);
        Message msg;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(1);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(skill.skillId);
            Service.gI().sendMessAllPlayerInMap(player, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void sendEffectStopCharge(Player player) {
        try {
            Message msg = new Message(-45);
            msg.writer().writeByte(3);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(-1);
            Service.gI().sendMessAllPlayerInMap(player, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void sendEffectEndCharge(Player player) {
        Message msg;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(5);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(player.playerSkill.skillSelect.skillId);
            Service.gI().sendMessAllPlayerInMap(player, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void sendEffectMonkey(Player player) {
        Skill skill = SkillUtil.getSkillbyId(player, Skill.BIEN_KHI);
        Message msg;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(6);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(skill.skillId);
            Service.gI().sendMessAllPlayerInMap(player, msg);
            msg.cleanup();
        } catch (Exception e) {
            nro.models.utils.Logger.logException(EffectSkillService.class, e);
        }
    }

    public void setIsBodyChangeTechnique(Player player) {
        player.effectSkill.isBodyChangeTechnique = true;
        Service.gI().sendThongBao(player, "Bạn đã bị biến thành Tiểu Đội Trưởng");
        PlayerService.gI().changeAndSendTypePK(player, 5);
        for (int i = player.zone.getPlayers().size() - 1; i >= 0; i--) {
            Player pl = player.zone.getPlayers().get(i);
            Service.gI().playerInfoUpdate(player, pl, "!Tiểu đội trưởng", 180, 181, 182);
        }
    }

    public void removeBodyChangeTechnique(Player player) {
        PlayerService.gI().changeAndSendTypePK(player, 0);
        player.effectSkill.isTanHinh = false;
    }
}
