package nro.models.services;

import nro.models.Bot.AiCombat;
import nro.models.Bot.AiPlayerSession;
import nro.models.Bot.AiTournamentMatch;
import nro.models.consts.ConstPlayer;
import nro.models.boss.Broly.Broly;
import nro.models.boss.Broly.SuperBroly;
import nro.models.consts.ConstAchievement;
import nro.models.intrinsic.Intrinsic;
import nro.models.mob.Mob;
import nro.models.mob.MobMe;
import nro.models.mob_bigboss.GauTuongCuop;
import nro.models.player.Pet;
import nro.models.player.Player;
import nro.models.player.NewSkill;
import nro.models.network.Message;
import java.io.IOException;
import nro.models.map.Zone;
import nro.models.map.service.MapService;
import nro.models.utils.Logger;
import nro.models.utils.SkillUtil;
import nro.models.utils.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import nro.models.boss.Boss;
import nro.models.boss.BossID;
import nro.models.npc.NonInteractiveNPC;
import nro.models.services_func.EffectMapService;
import nro.models.skill.Skill;
import nro.models.skill.PlayerSkill;

/**
 *
 * @author By Mr Blue
 *
 */
public class SkillService {

    private static final int SELF_DESTRUCTION_CHARGE_MS = 2000;
    private static final int MIN_MANUAL_SELF_DESTRUCTION_MS = 1500;
    private static SkillService instance;

    public static SkillService gI() {
        if (instance == null) {
            instance = new SkillService();
        }
        return instance;
    }

    public boolean useSkill(Player player, Player plTarget, Mob mobTarget, int status, Message msg) {
        if (player == null || player.beforeDispose || player.zone == null || player.location == null
                || player.nPoint == null || player.isDie() || player.playerSkill == null
                || player.playerSkill.skillSelect == null || player.playerSkill.skillSelect.template == null
                || ((player.isBoss || player.isPet) && player.playerSkill.prepareTuSat)
                || (plTarget != null && (plTarget.zone != player.zone || plTarget.location == null))
                || (mobTarget != null && (mobTarget.zone != player.zone || mobTarget.location == null))) {
            return false;
        }
        Skill selected = player.playerSkill.skillSelect;
        byte skillId = -1;
        short dx = -1;
        short dy = -1;
        byte dir = -1;
        short x = -1;
        short y = -1;
        if (status == 20) {
            if (msg == null || msg.reader() == null) {
                return false;
            }
            try {
                skillId = msg.reader().readByte();
                dx = msg.reader().readShort();
                dy = msg.reader().readShort();
                dir = msg.reader().readByte();
                x = msg.reader().readShort();
                y = msg.reader().readShort();
            } catch (IOException e) {
                return false;
            }
            if (skillId != Skill.SUPER_KAME && skillId != Skill.LIEN_HOAN_CHUONG && skillId != Skill.MA_PHONG_BA) {
                return false;
            }
            if (skillId != selected.template.id) {
                selectSkill(player, skillId);
                selected = player.playerSkill.skillSelect;
            }
            if (selected.template.id != skillId || selected.template.type != 4) {
                return false;
            }
        }
        if (selected.template.type != 4
                && (plTarget != null && !inEditedRange(player, selected, plTarget.location.x, plTarget.location.y)
                || mobTarget != null && !inEditedRange(player, selected, mobTarget.location.x, mobTarget.location.y))) {
            return false;
        }
        if (plTarget != null && player.clan != null && plTarget.clan != null && player.clan == plTarget.clan && MapService.gI().isMapBlackBallWar(plTarget.zone.map.mapId)) {
            Service.gI().chatJustForMe(player, plTarget, "Ê cùng bang mà");
            return false;
        }
        if (plTarget != null && (player.idNRNM != -1 || plTarget.idNRNM != -1) && player.clan != null && plTarget.clan != null && player.clan == plTarget.clan) {
            Service.gI().chatJustForMe(player, plTarget, "Ê cùng bang mà");
            return false;
        }
        if (plTarget != null && !Util.canDoWithTime(plTarget.lastTimeRevived, 1500)) {
            return false;
        }

        if (player.effectSkill != null && player.effectSkill.isHaveEffectSkill()) {
            return false;
        }
        if (player.playerSkill.skillSelect.template.type == 2 && canUseSkillWithMana(player) && canUseSkillWithCooldown(player)) {
            useSkillBuffToPlayer(player, plTarget);
            return true;
        }
        if ((plTarget != null && !canAttackPlayer(player, plTarget))
                || (mobTarget != null && mobTarget.isDie())
                || !canUseSkillWithMana(player) || !canUseSkillWithCooldown(player)) {
            return false;
        }
        if (player.effectSkill != null && player.effectSkill.isCharging) {
            EffectSkillService.gI().stopCharge(player);
        }
        switch (selected.template.type) {
            case 1 ->
                useSkillAttack(player, plTarget, mobTarget);
            case 3 ->
                useSkillAlone(player);
            case 4 -> {
                return useNewSkillNotFocus(player, plTarget, mobTarget, skillId, dx, dy, dir, x, y);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean inEditedRange(Player player, Skill skill, int targetX, int targetY) {
        return skill.inRange(Math.abs(player.location.x - targetX), Math.abs(player.location.y - targetY));
    }

    private boolean useNewSkillNotFocus(Player player, Player plTarget, Mob mobTarget, byte skillId, short dx, short dy, byte dir, short x, short y) {
        NewSkill newSkill = player.newSkill;
        if (newSkill == null) {
            return false;
        }
        try {
            if (skillId == -1 && (plTarget != null || mobTarget != null)) {
                skillId = player.playerSkill.skillSelect.template.id;
                dx = (short) player.location.x;
                dy = (short) player.location.y;
                if (plTarget != null) {
                    x = (short) plTarget.location.x;
                    y = (short) plTarget.location.y;
                } else {
                    x = (short) mobTarget.location.x;
                    y = (short) mobTarget.location.y;
                }
                dir = (byte) (dx > x ? -1 : 1);
            }
            if ((skillId != Skill.SUPER_KAME && skillId != Skill.LIEN_HOAN_CHUONG && skillId != Skill.MA_PHONG_BA)
                    || (dir != -1 && dir != 1) || !newSkill.setSkillSpecial(dir, dx, dy, x, y)) {
                return false;
            }
            newSkillNotFocus(player, 20);
            AchievementService.gI().checkDoneTask(player, ConstAchievement.TUYET_KY_THANH_THAO);
            affterUseSkill(player, skillId);
            return true;
        } catch (Exception e) {
            Logger.logException(SkillService.class, e, "Lỗi bắt đầu tuyệt kỹ");
            return false;
        }
    }

    public void updateSkillSpecial(Player player) {
        try {
            if (player.newSkill == null) {
                return;
            }
            if (player.beforeDispose || player.zone == null || player.isDie() || player.effectSkill == null
                    || player.effectSkill.isHaveEffectSkill() || player.newSkill.skillSelect == null
                    || player.newSkill.skillSelect.template == null) {
                player.newSkill.closeSkillSpecial();
                return;
            }
            Skill special = player.newSkill.skillSelect;
            int maxTargets = special.getTargetLimit();
            if (special.template.id == Skill.MA_PHONG_BA) {
                if (Util.canDoWithTime(player.newSkill.lastTimeSkillSpecial, NewSkill.TIME_GONG)) {
                    if (Util.isTrue(1, 50) && player.isPl()) {
                        Service.gI().sendThongBao(player, "Bạn đã kiệt sức vì dùng ma phong ba quá nhiều!");
                        player.setDie();
                    }
                    player.newSkill.lastTimeSkillSpecial = System.currentTimeMillis();
                    player.newSkill.closeSkillSpecial();
                    List<Player> playersMap;
                    if (player.isBoss) {
                        playersMap = player.zone.getNotBosses();
                    } else {
                        playersMap = player.zone.getHumanoids();
                    }

                    int radius = special.effectRadius(500);
                    for (Player playerMap : playersMap) {
                        if (player.newSkill.playersTaget.size() >= maxTargets) {
                            break;
                        }
                        if (playerMap == null || playerMap.id == player.id || playerMap.location == null
                                || !canAffectVillageTarget(player, playerMap)
                                || !inEditedRange(player, special, playerMap.location.x, playerMap.location.y)) {
                            continue;
                        }
                        if (player.newSkill.dir == -1 && !playerMap.isDie() && Util.getDistance(player, playerMap) <= radius && this.canAttackPlayer(player, playerMap)) {
                            player.newSkill.playersTaget.add(playerMap);

                        } else if (player.newSkill.dir == 1 && !playerMap.isDie() && Util.getDistance(player, playerMap) <= radius && this.canAttackPlayer(player, playerMap)) {
                            player.newSkill.playersTaget.add(playerMap);
                        }
                    }

                    if (!player.isBoss) {
                        for (Mob mobMap : player.zone.mobs) {
                            if (player.newSkill.playersTaget.size() + player.newSkill.mobsTaget.size() >= maxTargets) {
                                break;
                            }
                            if (mobMap == null || !inEditedRange(player, special, mobMap.location.x, mobMap.location.y)) {
                                continue;
                            }
                            if (player.newSkill.dir == -1 && !mobMap.isDie() && Util.getDistance(player, mobMap) <= radius) {
                                player.newSkill.mobsTaget.add(mobMap);
                                mobMap.addTemporaryEnemies(player);
                            } else if (player.newSkill.dir == 1 && !mobMap.isDie() && Util.getDistance(player, mobMap) <= radius) {
                                player.newSkill.mobsTaget.add(mobMap);
                                mobMap.addTemporaryEnemies(player);
                            }
                        }
                    }
                    newSkillNotFocus(player, 21);
                    EffectSkillService.gI().startUseMafuba(player, special.effectDuration(4000));
                }
            } else {
                if (player.newSkill.stepSkillSpecial == 0 && Util.canDoWithTime(player.newSkill.lastTimeSkillSpecial, NewSkill.TIME_GONG)) {
                    player.newSkill.lastTimeSkillSpecial = System.currentTimeMillis();
                    player.newSkill.stepSkillSpecial = 1;
                    newSkillNotFocus(player, 21);
                } else if (player.newSkill.stepSkillSpecial == 1 && !Util.canDoWithTime(player.newSkill.lastTimeSkillSpecial, NewSkill.TIME_GONG)) {
                    List<Player> playersMap;
                    if (player.isBoss) {
                        playersMap = player.zone.getNotBosses();
                    } else {
                        playersMap = player.zone.getHumanoids();
                    }

                    int remaining = maxTargets;
                    for (Player playerMap : playersMap) {
                        if (remaining <= 0) {
                            break;
                        }
                        if (playerMap == null || playerMap.id == player.id || playerMap.location == null
                                || !canAffectVillageTarget(player, playerMap)) {
                            continue;
                        }
                        if (player.newSkill.dir == -1 && player.location.x > playerMap.location.x && !playerMap.isDie()
                                && Math.abs(playerMap.location.x - player.newSkill._xPlayer) <= player.newSkill._xObjTaget
                                && Math.abs(playerMap.location.y - player.newSkill._yPlayer) <= player.newSkill._yObjTaget
                                && this.canAttackPlayer(player, playerMap)) {
                            this.playerAttackPlayer(player, playerMap, false);
                            remaining--;
                        }
                        if (player.newSkill.dir == 1 && player.location.x < playerMap.location.x && !playerMap.isDie()
                                && Math.abs(playerMap.location.x - player.newSkill._xPlayer) <= player.newSkill._xObjTaget
                                && Math.abs(playerMap.location.y - player.newSkill._yPlayer) <= player.newSkill._yObjTaget
                                && this.canAttackPlayer(player, playerMap)) {
                            this.playerAttackPlayer(player, playerMap, false);
                            remaining--;
                        }
                    }
                    if (!player.isBoss) {
                        for (Mob mobMap : player.zone.mobs) {
                            if (remaining <= 0) {
                                break;
                            }
                            if (mobMap == null) {
                                continue;
                            }
                            if (player.newSkill.dir == -1 && player.location.x > mobMap.location.x && !mobMap.isDie()
                                    && Math.abs(mobMap.location.x - player.newSkill._xPlayer) <= player.newSkill._xObjTaget
                                    && Math.abs(mobMap.location.y - player.newSkill._yPlayer) <= player.newSkill._yObjTaget) {
                                this.playerAttackMob(player, mobMap, false, false);
                                remaining--;
                            }
                            if (player.newSkill.dir == 1 && player.location.x < mobMap.location.x && !mobMap.isDie()
                                    && Math.abs(mobMap.location.x - player.newSkill._xPlayer) <= player.newSkill._xObjTaget
                                    && Math.abs(mobMap.location.y - player.newSkill._yPlayer) <= player.newSkill._yObjTaget) {
                                this.playerAttackMob(player, mobMap, false, false);
                                remaining--;
                            }
                        }
                    }
                } else if (player.newSkill.stepSkillSpecial == 1) {
                    player.newSkill.closeSkillSpecial();
                }
            }
        } catch (Exception e) {
            if (player.newSkill != null) {
                player.newSkill.closeSkillSpecial();
            }
            Logger.logException(SkillService.class, e, "Lỗi cập nhật tuyệt kỹ");
        }
    }

    public void sendCurrLevelSpecial(Player player, Skill skill) {
        Message message = null;
        try {
            message = Service.gI().messageSubCommand((byte) 62);
            message.writer().writeShort(skill.skillId);
            message.writer().writeByte(0);
            message.writer().writeShort(skill.currLevel);
            player.sendMessage(message);
        } catch (final IOException ex) {
        } finally {
            if (message != null) {
                message.cleanup();
            }
        }
    }

    // _______________________________NEW_SKILL_NOT_FOCUS_______________________________
    public void newSkillNotFocus(Player player, int status) {
        Message msg = null;
        try {
            NewSkill newSkill = player.newSkill;
            msg = new Message(-45);
            msg.writer().writeByte(status);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(newSkill.skillSelect.template.id);
            if (status == 20) {
                byte typeFrame = 4;
                switch (newSkill.skillSelect.template.id) {
                    case Skill.SUPER_KAME ->
                        typeFrame = 1;
                    case Skill.LIEN_HOAN_CHUONG ->
                        typeFrame = 2;
                    case Skill.MA_PHONG_BA ->
                        typeFrame = 3;
                }
                byte dir = newSkill.dir;
                short timeGong = NewSkill.TIME_GONG;
                boolean isFly = false;
                byte typePaint = newSkill.typePaint;
                byte typeItem = newSkill.typeItem;
                msg.writer().writeByte(typeFrame);
                msg.writer().writeByte(dir);
                msg.writer().writeShort(timeGong);
                msg.writer().writeByte((byte) (isFly ? 1 : 0));
                msg.writer().writeByte(typePaint);
                msg.writer().writeByte(typeItem);
            } else if (status == 21) {
                short pointX = (short) (newSkill._xPlayer + ((newSkill.dir == -1) ? (-newSkill._xObjTaget) : newSkill._xObjTaget));
                short pointY = (short) newSkill._yPlayer;
                short timeDame = NewSkill.TIME_GONG;
                short rangeDame = newSkill._yObjTaget;
                byte typePaint = newSkill.getTypePaint();
                byte typeItem = newSkill.getTypeItem();
                byte num = (byte) (player.newSkill.playersTaget.size() + player.newSkill.mobsTaget.size());
                msg.writer().writeShort(pointX);
                msg.writer().writeShort(pointY);
                msg.writer().writeShort(timeDame);
                msg.writer().writeShort(rangeDame);
                msg.writer().writeByte(typePaint);
                msg.writer().writeByte(num);
                if (num > 0) {
                    for (Player playerMap : player.newSkill.playersTaget) {
                        msg.writer().writeByte(1);
                        msg.writer().writeInt((int) playerMap.id);
                    }
                    for (Mob mobMap : player.newSkill.mobsTaget) {
                        msg.writer().writeByte(0);
                        msg.writer().writeByte(mobMap.id);
                    }
                }
                msg.writer().writeByte(typeItem);
            }
            Service.gI().sendMessAllPlayerInMap(player, msg);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    public void learSkillSpecial(Player player, byte skillID) {
        Message message = null;
        try {
            Skill curSkill = SkillUtil.createSkill(skillID, 1);
            SkillUtil.setSkill(player, curSkill);
            message = Service.gI().messageSubCommand((byte) 23);
            message.writer().writeShort(curSkill.skillId);
            player.sendMessage(message);
            message.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (message != null) {
                message.cleanup();
                message = null;
            }

        }
    }

    public void useSkillAttack(Player player, Player plTarget, Mob mobTarget) {
        if (player.effectSkill != null && player.effectSkill.useTroi) {
            EffectSkillService.gI().removeUseTroi(player);
        }
        if (!player.isBoss) {
            if (player.isPet) {
                if (player.nPoint.stamina > 0) {
                    player.nPoint.numAttack++;
                    boolean haveCharmPet = ((Pet) player).master.charms != null && ((Pet) player).master.charms.tdDeTu > System.currentTimeMillis();
                    if (haveCharmPet ? player.nPoint.numAttack >= 5 : player.nPoint.numAttack >= 2) {
                        player.nPoint.numAttack = 0;
                        player.nPoint.stamina--;
                    }
                } else {
                    ((Pet) player).askPea();
                    return;
                }
            } else {
                if (player.nPoint.stamina > 0) {
                    if (player.charms.tdDeoDai < System.currentTimeMillis()) {
                        player.nPoint.numAttack++;
                        if (player.nPoint.numAttack == 500) {
                            player.nPoint.numAttack = 0;
                            player.nPoint.stamina--;
                            PlayerService.gI().sendCurrentStamina(player);
                        }
                    }
                } else {
                    Service.gI().sendThongBao(player, "Thể lực đã cạn kiệt, hãy nghỉ ngơi để lấy lại sức");
                    return;
                }
            }
        }
        Skill selected = player.playerSkill.skillSelect;
        List<Mob> mobs;
        boolean miss = false;
        boolean deductManaAfterHit = true;
        if (player.playerSkill.skillSelect.template.id == Skill.KAMEJOKO || player.playerSkill.skillSelect.template.id == Skill.MASENKO || player.playerSkill.skillSelect.template.id == Skill.ANTOMIC) {
            if (!player.isBoss && !player.isBot && !player.isPet) {
            }
        }
        switch (player.playerSkill.skillSelect.template.id) {
            case Skill.KAIOKEN:
                KaiokenCost cost = getKaiokenCost(player);
                if (!cost.canPay(player)) {
                    break;
                }
                player.nPoint.setHp(player.nPoint.hp - cost.hp());
                if (cost.usesSetKi()) {
                    player.nPoint.setMp(player.nPoint.mp - cost.ki());
                    deductManaAfterHit = false;
                }
                Service.gI().sendEffAllPlayer(player, 1027, 1, -1, 20);
                PlayerService.gI().sendInfoHpMpMoney(player);
                Service.gI().Send_Info_NV(player);
            case Skill.DRAGON:
            case Skill.DEMON:
            case Skill.GALICK:
            case Skill.LIEN_HOAN:
                if (!selected.hasCustomRange() && player.zone != null && player.zone.map.mapId != 113
                        && plTarget != null && Util.getDistance(player, plTarget) > Skill.RANGE_ATTACK_CHIEU_DAM) {
                    miss = true;
                }
                if (!selected.hasCustomRange() && mobTarget != null
                        && Util.getDistance(player, mobTarget) > Skill.RANGE_ATTACK_CHIEU_DAM) {
                    miss = true;
                }
            case Skill.KAMEJOKO:
            case Skill.MASENKO:
            case Skill.ANTOMIC:
                if (plTarget != null) {
                    playerAttackPlayer(player, plTarget, miss);
                }
                if (mobTarget != null) {
                    playerAttackMob(player, mobTarget, miss, false);
                }
                if (player.mobMe != null) {
                    player.mobMe.attack(plTarget, mobTarget, miss);
                }
                if (player.playerSkill != null
                        && player.playerSkill.skillSelect != null
                        && player.playerSkill.skillSelect.template != null) {
                    affterUseSkill(player, player.playerSkill.skillSelect.template.id, deductManaAfterHit);
                }
                break;
            //******************************************************************
            case Skill.QUA_CAU_KENH_KHI:
                if (!player.playerSkill.prepareQCKK) {
                    //bắt đầu tụ quả cầu
                    player.playerSkill.prepareQCKK = true;
                    player.playerSkill.lastTimePrepareQCKK = System.currentTimeMillis();
                    sendPlayerPrepareSkill(player, 4000);
                } else {
                    //ném cầu
                    player.playerSkill.prepareQCKK = false;
                    mobs = new ArrayList<>();
                    int radius = selected.effectRadius(SkillUtil.getRangeQCKK(selected.point));
                    int splashLimit = selected.getTargetLimit() - 1;
                    if (plTarget != null) {
                        playerAttackPlayer(player, plTarget, false);
                        if (!player.isBoss) {
                            for (Mob mob : player.zone.mobs) {
                                if (mobs.size() >= splashLimit) {
                                    break;
                                }
                                if (!mob.isDie() && Util.getDistance(plTarget, mob) <= radius) {
                                    mobs.add(mob);
                                }
                            }
                        }
                    }
                    if (mobTarget != null) {
                        if (!player.isBoss) {
                            playerAttackMob(player, mobTarget, false, true);
                            for (Mob mob : player.zone.mobs) {
                                if (mobs.size() >= splashLimit) {
                                    break;
                                }
                                if (!mob.equals(mobTarget) && !mob.isDie() && Util.getDistance(mob, mobTarget) <= radius) {
                                    mobs.add(mob);
                                }
                            }
                        }
                    }
                    for (Mob mob : mobs) {
                        mob.injured(player, player.nPoint.getDameAttack(true), true);
                    }
                    PlayerService.gI().sendInfoHpMpMoney(player);
                    affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                }
                break;
            case Skill.MAKANKOSAPPO:
                if (!player.playerSkill.prepareLaze) {
                    //bắt đầu nạp laze
                    player.playerSkill.prepareLaze = true;
                    player.playerSkill.lastTimePrepareLaze = System.currentTimeMillis();
                    sendPlayerPrepareSkill(player, 3000);
                } else {
                    //bắn laze
                    player.playerSkill.prepareLaze = false;
                    if (plTarget != null) {
                        playerAttackPlayer(player, plTarget, false);
                    }
                    if (mobTarget != null) {
                        playerAttackMob(player, mobTarget, false, true);
                    }
                    affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                }
                PlayerService.gI().sendInfoHpMpMoney(player);
                break;
            case Skill.SOCOLA:
                EffectSkillService.gI().sendEffectUseSkill(player, Skill.SOCOLA);
                int timeSocola = selected.effectDuration(SkillUtil.getTimeSocola());
                if (plTarget != null) {
                    EffectSkillService.gI().setSocola(plTarget, System.currentTimeMillis(), timeSocola);
                    Service.gI().Send_Caitrang(plTarget);
                    ItemTimeService.gI().sendItemTime(plTarget, 4133, timeSocola / 1000);
                }
                if (mobTarget != null) {
                    EffectSkillService.gI().sendMobToSocola(player, mobTarget, timeSocola);
                }
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.DICH_CHUYEN_TUC_THOI:
                int timeChoangDCTT = selected.effectDuration(SkillUtil.getTimeDCTT(selected.point));
                if (plTarget != null) {
                    if (player.isBoss) {
                        Service.gI().chat(player, "Dịch chuyển tức thời");
                    }
                    Service.gI().setPos(player, plTarget.location.x, plTarget.location.y);
                    playerAttackPlayer(player, plTarget, miss);
                    EffectSkillService.gI().setBlindDCTT(plTarget, System.currentTimeMillis(), timeChoangDCTT);
                    EffectSkillService.gI().sendEffectPlayer(player, plTarget, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.BLIND_EFFECT);
                    PlayerService.gI().sendInfoHpMpMoney(plTarget);
                    ItemTimeService.gI().sendItemTime(plTarget, 3779, timeChoangDCTT / 1000);
                }
                if (mobTarget != null) {
                    Service.gI().setPos(player, mobTarget.location.x, mobTarget.location.y);
                    playerAttackMob(player, mobTarget, false, false);
                    mobTarget.effectSkill.setStartBlindDCTT(System.currentTimeMillis(), timeChoangDCTT);
                    EffectSkillService.gI().sendEffectMob(player, mobTarget, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.BLIND_EFFECT);
                }
                player.nPoint.isCrit100 = true;
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.THOI_MIEN:
                EffectSkillService.gI().sendEffectUseSkill(player, Skill.THOI_MIEN);
                int timeSleep = selected.effectDuration(SkillUtil.getTimeThoiMien(selected.point));
                if (plTarget != null) {
                    EffectSkillService.gI().setThoiMien(plTarget, System.currentTimeMillis(), timeSleep);
                    EffectSkillService.gI().sendEffectPlayer(player, plTarget, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.SLEEP_EFFECT);
                    ItemTimeService.gI().sendItemTime(plTarget, 3782, timeSleep / 1000);
                }
                if (mobTarget != null) {
                    mobTarget.effectSkill.setThoiMien(System.currentTimeMillis(), timeSleep);
                    EffectSkillService.gI().sendEffectMob(player, mobTarget, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.SLEEP_EFFECT);
                }
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.TROI:
                EffectSkillService.gI().sendEffectUseSkill(player, Skill.TROI);
                int timeHold = selected.effectDuration(SkillUtil.getTimeTroi(selected.point));
                if (plTarget instanceof Boss && ((Boss) plTarget).id == BossID.BABY) {
                    timeHold = 5000;
                }
                if (mobTarget instanceof GauTuongCuop) {
                    timeHold = 5000;
                }
                Player holdTarget = plTarget != null && !plTarget.playerSkill.prepareQCKK
                        && !plTarget.playerSkill.prepareLaze && !plTarget.playerSkill.prepareTuSat ? plTarget : null;
                EffectSkillService.gI().startPlayerHold(player, holdTarget, mobTarget, timeHold);
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
        }
        if (!player.isBoss) {
            if (player.playerSkill != null && player.playerSkill.skillSelect != null && player.playerSkill.skillSelect.template != null) {
                int skillId = player.playerSkill.skillSelect.template.id;
                switch (skillId) {
                    case Skill.KAMEJOKO:
                    case Skill.MASENKO:
                    case Skill.ANTOMIC:
                    case Skill.DRAGON:
                    case Skill.DEMON:
                    case Skill.GALICK:
                    case Skill.LIEN_HOAN:
                    case Skill.KAIOKEN:
                    case Skill.QUA_CAU_KENH_KHI:
                    case Skill.MAKANKOSAPPO:
                    case Skill.DICH_CHUYEN_TUC_THOI:
                        player.effectSkin.lastTimeAttack = System.currentTimeMillis();
                        break;
                }
                AchievementService.gI().checkDoneTaskUseSkill(player);
                player.doesNotAttack = false;
                player.lastTimePlayerNotAttack = System.currentTimeMillis();
            } else {
            }
        }
    }

    public void useSkillAlone(Player player) {
        Skill selected = player.playerSkill.skillSelect;
        List<Mob> mobs;
        List<Player> players;
        switch (player.playerSkill.skillSelect.template.id) {
            case Skill.THAI_DUONG_HA_SAN:
                int timeStun = selected.effectDuration(SkillUtil.getTimeStun(selected.point));
                int radius = selected.effectRadius(SkillUtil.getRangeStun(selected.point));
                int maxTargets = selected.getTargetLimit();
                if (player.setClothes.thienXinHang == 5) {
                    timeStun *= 2;
                }
                mobs = new ArrayList<>();
                players = new ArrayList<>();
                if (!MapService.gI().isMapOffline(player.zone.map.mapId)) {
                    List<Player> playersMap;
                    if (player.isBoss) {
                        playersMap = player.zone.getNotBosses();
                    } else {
                        playersMap = player.zone.getHumanoids();
                    }
                    for (Player pl : playersMap) {
                        if (players.size() >= maxTargets) {
                            break;
                        }
                        if (pl != null && !player.equals(pl) && pl.nPoint != null && !pl.nPoint.khangTDHS) {
                            if (Util.getDistance(player, pl) <= radius
                                    && canAffectVillageTarget(player, pl)
                                    && canAttackPlayer(player, pl)) {
                                if (player.isPet && ((Pet) player).master.equals(pl)) {
                                    continue;
                                }
                                String[] text = {"Mắt của ta", "Chói mắt quá", "Đui mắt rồi", "Mù mắt rồi"};
                                Service.gI().chat(pl, text[Util.nextInt(text.length)]);
                                EffectSkillService.gI().startStun(pl, System.currentTimeMillis(), timeStun);
                                players.add(pl);
                            }
                        }
                    }
                }
                if (!player.isBoss) {
                    for (Mob mob : player.zone.mobs) {
                        if (mobs.size() + players.size() >= maxTargets) {
                            break;
                        }
                        if (Util.getDistance(player, mob) <= radius) {
                            mob.effectSkill.startStun(System.currentTimeMillis(), timeStun);
                            mobs.add(mob);
                        }
                    }
                }
                EffectSkillService.gI().sendEffectBlindThaiDuongHaSan(player, players, mobs, timeStun);
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.DE_TRUNG:
                EffectSkillService.gI().sendEffectUseSkill(player, Skill.DE_TRUNG);
                if (player.mobMe != null) {
                    player.mobMe.mobMeDie();
                    player.mobMe.dispose();
                    player.mobMe = null;
                }
                player.mobMe = new MobMe(player);
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.BIEN_KHI:
                EffectSkillService.gI().startUseSkillMonkey(player);
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.KHIEN_NANG_LUONG:
                EffectSkillService.gI().setStartShield(player);
                EffectSkillService.gI().sendEffectPlayer(player, player, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.SHIELD_EFFECT);
                ItemTimeService.gI().sendItemTime(player, 3784, player.effectSkill.timeShield / 1000);
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.HUYT_SAO:
                int tileHP = selected.effectPercent(SkillUtil.getPercentHPHuytSao(selected.point));
                int duration = selected.effectDuration(30_000);
                if (player.zone != null) {
                    if (!MapService.gI().isMapOffline(player.zone.map.mapId)) {
                        if (!player.isBoss) {
                            List<Player> playersMap = player.zone.getHumanoids();
                            for (Player pl : playersMap) {
                                if (!canShareTournamentBenefit(player, pl)) {
                                    continue;
                                }
                                if (pl.effectSkill.useTroi) {
                                    EffectSkillService.gI().removeUseTroi(pl);
                                }
                                if (!pl.isBoss && pl.gender != ConstPlayer.NAMEC
                                        && player.cFlag == pl.cFlag) {
                                    EffectSkillService.gI().setStartHuytSao(pl, tileHP, duration);
                                    EffectSkillService.gI().sendEffectPlayer(pl, pl, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.HUYT_SAO_EFFECT);
                                    pl.nPoint.calPoint();
                                    pl.nPoint.setHp(pl.nPoint.hp + (long) pl.nPoint.hp * tileHP / 100);
                                    Service.gI().point(pl);
                                    Service.gI().Send_Info_NV(pl);
                                    ItemTimeService.gI().sendItemTime(pl, 3781, duration / 1000);
                                    PlayerService.gI().sendInfoHpMp(pl);
                                } else if (!pl.isBoss && pl.gender == ConstPlayer.NAMEC && player.cFlag == pl.cFlag) {
                                    int hpLoss = pl.nPoint.hpMax / 10;
                                    if (pl.nPoint.hp > hpLoss) {
                                        pl.nPoint.setHP(pl.nPoint.hp - hpLoss);
                                    }
                                    Service.gI().point(pl);
                                    Service.gI().Send_Info_NV(pl);
                                }
                            }
                        } else {
                            List<Player> playersMap = player.zone.getBosses();
                            for (Player pl : playersMap) {
                                if (pl.effectSkill.useTroi) {
                                    EffectSkillService.gI().removeUseTroi(pl);
                                }
                                EffectSkillService.gI().setStartHuytSao(pl, tileHP, duration);
                                EffectSkillService.gI().sendEffectPlayer(pl, pl, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.HUYT_SAO_EFFECT);
                                pl.nPoint.calPoint();
                                pl.nPoint.setHp(pl.nPoint.hp + (long) pl.nPoint.hp * tileHP / 100);
                                Service.gI().point(pl);
                                Service.gI().Send_Info_NV(pl);
                                ItemTimeService.gI().sendItemTime(pl, 3781, duration / 1000);
                                PlayerService.gI().sendInfoHpMp(pl);
                            }
                        }
                    } else {
                        EffectSkillService.gI().setStartHuytSao(player, tileHP, duration);
                        EffectSkillService.gI().sendEffectPlayer(player, player, EffectSkillService.TURN_ON_EFFECT, EffectSkillService.HUYT_SAO_EFFECT);
                        player.nPoint.calPoint();
                        player.nPoint.setHp(player.nPoint.hp + (long) player.nPoint.hp * tileHP / 100);
                        Service.gI().point(player);
                        Service.gI().Send_Info_NV(player);
                        ItemTimeService.gI().sendItemTime(player, 3781, duration / 1000);
                        PlayerService.gI().sendInfoHpMp(player);
                    }
                }
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                break;
            case Skill.TAI_TAO_NANG_LUONG:
                EffectSkillService.gI().startCharge(player);
                affterUseSkill(player, player.playerSkill.skillSelect.template.id);
                Service.gI().sendEffAllPlayer(player, 284, 1, -1, -1);
                break;
            case Skill.TU_SAT:
                useSelfDestruction(player, selected);
                break;
        }
    }

    private void useSelfDestruction(Player player, Skill selected) {
        PlayerSkill skills = player.playerSkill;
        boolean automatic = player.isBoss || player.isPet;
        Zone zone = player.zone;
        if (!skills.prepareTuSat) {
            long preparationStartedAt = System.currentTimeMillis();
            skills.lastTimePrepareTuSat = preparationStartedAt;
            skills.prepareTuSat = true;
            sendPlayerPrepareBom(player, SELF_DESTRUCTION_CHARGE_MS);
            if (automatic) {
                NewSkill.scheduleCompletion(() -> finishAutomaticSelfDestruction(player, skills, selected, zone, preparationStartedAt),
                        SELF_DESTRUCTION_CHARGE_MS);
            }
            return;
        }
        if (automatic) {
            return;
        }
        skills.prepareTuSat = false;
        if (!Util.canDoWithTime(skills.lastTimePrepareTuSat, MIN_MANUAL_SELF_DESTRUCTION_MS)) {
            selected.lastTimeUseThisSkill = System.currentTimeMillis();
            if (player.isPl()) {
                Service.gI().sendTimeSkill(player, selected);
            }
            return;
        }
        detonateSelfDestruction(player, selected, zone);
    }

    private void finishAutomaticSelfDestruction(Player player, PlayerSkill skills, Skill selected, Zone zone, long preparationStartedAt) {
        if (player.playerSkill != skills || !skills.prepareTuSat || skills.lastTimePrepareTuSat != preparationStartedAt) {
            return;
        }
        try {
            if (!player.beforeDispose && player.zone == zone && player.location != null && !player.isDie()
                    && player.effectSkill != null && !player.effectSkill.isHaveEffectSkill()) {
                skills.skillSelect = selected;
                detonateSelfDestruction(player, selected, zone);
            }
        } catch (RuntimeException ex) {
            Logger.logException(SkillService.class, ex, "Lỗi phát nổ khi dùng Tự sát");
        } finally {
            skills.prepareTuSat = false;
        }
    }

    private void detonateSelfDestruction(Player player, Skill selected, Zone zone) {
        int radius = selected.effectRadius(SkillUtil.getRangeBom(selected.point));
        if (player.setClothes.cadicM >= 2) {
            radius += 200;
        }
        long damage = player.nPoint.hp;
        if (player.setClothes.cadicM == 4) {
            damage += player.nPoint.hpMax * 20L / 100;
        } else if (player.setClothes.cadicM == 5) {
            damage += player.nPoint.hpMax * 50L / 100;
        }
        int remaining = selected.getTargetLimit();
        if (!player.isBoss) {
            for (Mob mob : zone.mobs) {
                if (remaining <= 0 || player.zone != zone) {
                    break;
                }
                if (mob != null && !mob.isDie() && Util.getDistance(player, mob) <= radius) {
                    mob.injured(player, damage, true);
                    remaining--;
                }
            }
        }
        List<Player> players = player.isBoss ? zone.getNotBosses() : zone.getHumanoids();
        if (!MapService.gI().isMapOffline(zone.map.mapId)) {
            for (Player target : players) {
                if (remaining <= 0 || player.zone != zone) {
                    break;
                }
                if (player != target && target.zone == zone && target.location != null
                        && canAffectVillageTarget(player, target) && canAttackPlayer(player, target)
                        && Util.getDistance(player, target) <= radius) {
                    long targetDamage = target.isBoss ? damage / (player.effectSkill.isMonkey ? 3 : 2) : damage;
                    target.injured(player, targetDamage, MapService.gI().isMapYardart(zone.map.mapId), false);
                    remaining--;
                    PlayerService.gI().sendInfoHpMpMoney(target);
                    Service.gI().Send_Info_NV(target);
                    Service.gI().reload_HP_NV(target);
                }
            }
        }
        affterUseSkill(player, selected.template.id);
        if (!player.isBoss && !player.isPet) {
            player.setDie();
        }
        if (player.effectSkill.tiLeHPHuytSao != 0) {
            player.effectSkill.tiLeHPHuytSao = 0;
            EffectSkillService.gI().removeHuytSao(player);
        }
    }

    private void useSkillBuffToPlayer(Player player, Player plTarget) {
        Message msg = null;
        if (player.playerSkill.skillSelect.template.id == Skill.TRI_THUONG) {
            List<Player> players = new ArrayList<>();
            Skill selected = player.playerSkill.skillSelect;
            int point = selected.point;
            int percentTriThuong = selected.effectPercent(SkillUtil.getPercentTriThuong(point));
            AiTournamentMatch tournament = tournamentMatch(playerOwner(player), playerOwner(plTarget));
            boolean soloHeal = player == plTarget && (tournament != null ? tournament.isActive() : isVillageBot(player));
            if (soloHeal || canShareTournamentBenefit(player, plTarget) && canHsPlayer(player, plTarget)) {
                players.add(plTarget);
                List<Player> playersMap = soloHeal ? List.of() : player.zone.getNotBosses();
                for (Player pl : playersMap) {
                    if (players.size() >= selected.getTargetLimit()) {
                        break;
                    }
                    if (!pl.equals(plTarget) && point > 1) {
                        if (canHsPlayer(player, plTarget) && canShareTournamentBenefit(player, pl)
                                && Util.getDistance(player, pl) <= 300) {
                            players.add(pl);
                        }
                    }
                }
                for (Player pl : players) {
                    try {
                        msg = new Message(-60);
                        msg.writer().writeInt((int) player.id); //id pem
                        msg.writer().writeByte(player.playerSkill.skillSelect.skillId); //skill pem
                        msg.writer().writeByte(1); //số người pem
                        msg.writer().writeInt((int) pl.id); //id ăn pem
                        msg.writer().writeByte(0); //read continue
                        Service.gI().sendMessAllPlayerInMap(pl, msg);
                        boolean isDie = pl.isDie();
                        player.nPoint.setHP(player.nPoint.getHP() + (long) player.nPoint.hpMax * percentTriThuong / 100);
                        pl.nPoint.setHP(pl.nPoint.getHP() + (long) pl.nPoint.hpMax * percentTriThuong / 100);
                        pl.nPoint.setMP(pl.nPoint.getMP() + (long) pl.nPoint.mpMax * percentTriThuong / 100);
                        if (isDie) {
                            AchievementService.gI().checkDoneTask(pl, ConstAchievement.CHAM_SOC_DAC_BIET);
                            Service.gI().chat(pl, "Cảm ơn " + player.name + " đã hồi sinh mình");
                            Service.gI().Send_Info_NV(player);
                            Service.gI().hsChar(pl, pl.nPoint.getHP(), pl.nPoint.getMP());
                            PlayerService.gI().sendInfoHpMpMoney(pl);
                            PlayerService.gI().sendInfoHpMp(player);
                        } else {
                            Service.gI().chat(pl, "Cảm ơn " + player.name + " đã cứu mình");
                            Service.gI().Send_Info_NV(player);
                            PlayerService.gI().sendInfoHpMp(pl);
                            PlayerService.gI().sendInfoHpMp(player);
                        }
                        Service.gI().Send_Info_NV(pl);
                    } catch (Exception e) {
                        e.printStackTrace();
                    } finally {
                        if (msg != null) {
                            msg.cleanup();
                        }
                    }
                }
            }
            affterUseSkill(player, player.playerSkill.skillSelect.template.id);
        }
    }

    private void phanSatThuong(Player plAtt, Player plTarget, long dame) {
        if (plAtt != null) {
            int percentPST = plTarget.nPoint.tlPST;
            if (percentPST > 0 && dame > 0 && plAtt.nPoint.hp > 1) {
                int damePST = (int) Math.min(dame * percentPST / 100L, plAtt.nPoint.hp - 1L);
                Message msg = null;
                try {
                    msg = new Message(56);
                    msg.writer().writeInt((int) plAtt.id);
                    if (plAtt.isBoss && !(plAtt instanceof Broly || plAtt instanceof SuperBroly)) {
                        if (damePST > plAtt.nPoint.hpMax / 100) {
                            int giamdame = 0;
                            if (plAtt.nPoint.hpMax / 200 > 1) {
                                giamdame = Util.nextInt(plAtt.nPoint.hpMax / 200);
                            }
                            damePST = plAtt.nPoint.hpMax / 100 - giamdame;
                        }
                    }
                    int hpAfter;
                    synchronized (plAtt) {
                        if (damePST <= 0 || plAtt.nPoint.hp <= 1 || !canReflectVillageDamage(plAtt, plTarget)) {
                            return;
                        }
                        int hpBefore = plAtt.nPoint.hp;
                        plAtt.injured(plAtt, Math.min(damePST, hpBefore - 1), true, false);
                        hpAfter = plAtt.nPoint.hp;
                        damePST = Math.max(0, hpBefore - hpAfter);
                    }
                    msg.writer().writeInt(hpAfter);
                    msg.writer().writeInt(damePST);
                    msg.writer().writeBoolean(false);
                    msg.writer().writeByte(36);
                    Service.gI().sendMessAllPlayerInMap(plAtt, msg);
                } catch (Exception e) {
                    Logger.logException(SkillService.class, e);
                } finally {
                    if (msg != null) {
                        msg.cleanup();
                    }
                }
            }
        }
    }

    private void hutHPMP(Player player, long dame, Player pl, Mob mob) {
        int tiLeHutHp = player.nPoint.getTileHutHp(mob != null);
        int tiLeHutMp = player.nPoint.getTiLeHutMp();
        long hpHoi = dame * tiLeHutHp / 100;
        long mpHoi = dame * tiLeHutMp / 100;
        if (hpHoi > 0 || mpHoi > 0) {
            int x = -1;
            int y = -1;
            if (pl != null) {
                x = pl.location.x;
                y = pl.location.y;
            } else if (mob != null) {
                x = mob.location.x;
                y = mob.location.y;
            }
            EffectMapService.gI().sendEffectMapToAllInMap(player, 37, 3, 1, x, y, -1);
            PlayerService.gI().hoiPhuc(player, hpHoi, mpHoi);
        }
    }

    private void playerAttackPlayer(Player plAtt, Player plInjure, boolean miss) {
        if (plInjure.zone != plAtt.zone || plInjure.isDie()) {
            return;
        }
        if (plInjure.effectSkill.anTroi) {
            plAtt.nPoint.isCrit100 = true;
        }
        long dameAttack = plAtt.nPoint.getDameAttack(false, plInjure.nPoint);
        if (plAtt.isPl() && plAtt.effectSkin != null && plAtt.effectSkin.isXDame) {
            plAtt.effectSkin.isXDame = false;
            if (plInjure.isBoss) {
                dameAttack /= 3;
            }
        }
        int dameHit = 0;
        int hpLost = 0;
        if (!miss && dameAttack > 0) {
            synchronized (plInjure) {
                if (plInjure.zone != plAtt.zone || plInjure.isDie() || !canAffectVillageTarget(plAtt, plInjure)) {
                    return;
                }
                int hpBefore = plInjure.nPoint.hp;
                int reportedDamage = plInjure.injured(plAtt, dameAttack, false, false);
                hpLost = Math.max(0, hpBefore - plInjure.nPoint.hp);
                if (hpLost > 0) {
                    dameHit = Math.max(hpLost, reportedDamage);
                }
            }
        }
        if (plAtt.playerSkill == null) {
            return;
        }
        if (dameHit > 0) {
            int damePST = plInjure.effectSkill != null && plInjure.effectSkill.isShielding && plInjure.idMark != null
                    ? plInjure.idMark.getDamePST() : dameHit;
            phanSatThuong(plAtt, plInjure, damePST);
            hutHPMP(plAtt, dameHit, plInjure, null);
        }
        Message msg = null;
        try {
            msg = new Message(-60);
            msg.writer().writeInt((int) plAtt.id); //id pem
            msg.writer().writeByte(plAtt.playerSkill.skillSelect.skillId); //skill pem
            msg.writer().writeByte(1); //số người pem
            msg.writer().writeInt((int) plInjure.id); //id ăn pem
            msg.writer().writeByte(1); //read continue
            msg.writer().writeByte(0); //type skill
            msg.writer().writeInt(hpLost); // HP actually lost
            msg.writer().writeBoolean(plInjure.isDie()); //is die
            msg.writer().writeBoolean(plAtt.nPoint.isCrit); //crit
            Service.gI().sendMessAllPlayerInMap(plAtt, msg);
            Service.gI().reload_HP_NV(plInjure);
            if (plAtt.isPl() && plInjure.isPl() && plAtt.typePk == ConstPlayer.PK_PVP_2 && plInjure.typePk == ConstPlayer.PK_PVP_2) {
                long reward = plAtt.nPoint.calSucManhTiemNang(dameHit / 10);
                int levelDivisor = Service.gI().getRewardLevelDifference(plAtt, plInjure) + 1;
                Service.gI().addSMTN(plInjure, (byte) 2, reward / levelDivisor, false);
            }
            if (plInjure.isDie() && !plAtt.isBoss && !plInjure.isBoss && MapService.gI().isMapMaBu(plInjure.zone.map.mapId)) {
                plAtt.fightMabu.changePoint((byte) 5);
            }
        } catch (Exception e) {
            Logger.logException(SkillService.class, e);
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    private void playerAttackMob(Player plAtt, Mob mob, boolean miss, boolean dieWhenHpFull) {
        if (mob == null || mob.isDie() || plAtt == null || mob.zone != plAtt.zone
                || plAtt.nPoint == null || plAtt.playerSkill == null) {
            return;
        }

        long dameHit = plAtt.nPoint.getDameAttack(true);

        if (plAtt.effectSkin != null && plAtt.effectSkin.isXDame) {
            plAtt.effectSkin.isXDame = false;
        }

        if (plAtt.charms != null && plAtt.charms.tdBatTu > System.currentTimeMillis() && plAtt.nPoint.hp <= 1) {
            if (plAtt.nPoint.hp < 1) {
                plAtt.nPoint.hp = 1;
            }
            if (!plAtt.isPet) {
                dameHit = 0;
                Service.gI().sendThongBao(plAtt, "Bạn đang được bùa bất tử bảo vệ không thể tấn công!");
            }
        }

        if (plAtt.charms != null && plAtt.charms.tdManhMe > System.currentTimeMillis()) {
            dameHit += (dameHit * 150 / 100);
        }

        if (plAtt.isPet) {
            Pet pet = (Pet) plAtt;
            if (pet.master != null && pet.master.charms != null && pet.master.charms.tdDeTu > System.currentTimeMillis()) {
                dameHit *= 2;
            }
        }

        if (miss) {
            dameHit = 0;
        }

        dameHit = Math.min(dameHit, Integer.MAX_VALUE);
        sendPlayerAttackMob(plAtt, mob);
        if (dameHit > 0) {
            hutHPMP(plAtt, dameHit, null, mob);
            mob.injured(plAtt, dameHit, dieWhenHpFull);
        } else {
            mob.showMiss();
        }
    }

    public void sendPlayerPrepareSkill(Player player, int affterMiliseconds) {
        Message msg = null;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(4);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(player.playerSkill.skillSelect.skillId);
            msg.writer().writeShort(affterMiliseconds);
            Service.gI().sendMessAllPlayerInMap(player, msg);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    public void sendPlayerPrepareBom(Player player, int affterMiliseconds) {
        Message msg = null;
        try {
            msg = new Message(-45);
            msg.writer().writeByte(7);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeShort(player.playerSkill.skillSelect.skillId);
            msg.writer().writeShort(affterMiliseconds);
            Service.gI().sendMessAllPlayerInMap(player, msg);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    private KaiokenCost getKaiokenCost(Player player) {
        int setPercent = switch (player.setClothes.thanVuTruKaio) {
            case 4 -> 4;
            case 5 -> 2;
            default -> 0;
        };
        if (setPercent == 0) {
            return new KaiokenCost(player.nPoint.hpMax / 100 * 10, -1);
        }
        return new KaiokenCost((int) (player.nPoint.hpMax * (long) setPercent / 100),
                (int) (player.nPoint.mpMax * (long) setPercent / 100));
    }

    private record KaiokenCost(int hp, int ki) {
        boolean usesSetKi() {
            return ki >= 0;
        }

        boolean canPay(Player player) {
            return player.nPoint.hp > hp && (!usesSetKi() || player.nPoint.mp >= ki);
        }
    }

    public boolean canUseSkillWithMana(Player player) {
        if (player.playerSkill.skillSelect != null) {
            if (player.playerSkill.skillSelect.template.id == Skill.KAIOKEN) {
                KaiokenCost cost = getKaiokenCost(player);
                boolean canPay = cost.canPay(player);
                if (cost.usesSetKi() || !canPay) {
                    return canPay;
                }
            }
            switch (player.playerSkill.skillSelect.template.manaUseType) {
                case 0 -> {
                    return player.nPoint.mp >= player.playerSkill.skillSelect.getManaUse();
                }
                case 1 -> {
                    long mpUse = player.nPoint.mpMax * (long) player.playerSkill.skillSelect.getManaUse() / 100;
                    return player.nPoint.mp >= mpUse;
                }
                case 2 -> {
                    return player.nPoint.mp > 0;
                }
                default -> {
                    return false;
                }
            }
        } else {
            return false;
        }
    }

    public boolean canUseSkillWithCooldown(Player player) {
        return Util.canDoWithTime(player.playerSkill.skillSelect.lastTimeUseThisSkill,
                player.playerSkill.skillSelect.getCooldown() - 50);
    }

    public void affterUseSkill(Player player, int skillId) {
        affterUseSkill(player, skillId, true);
    }

    private void affterUseSkill(Player player, int skillId, boolean deductMana) {
        Intrinsic intrinsic = player.playerIntrinsic.intrinsic;
        switch (skillId) {
            case Skill.DICH_CHUYEN_TUC_THOI -> {
                if (intrinsic.id == 6) {
                    player.nPoint.dameAfter = intrinsic.param1;
                }
            }
            case Skill.THOI_MIEN -> {
                if (intrinsic.id == 7) {
                    player.nPoint.dameAfter = intrinsic.param1;
                }
            }
            case Skill.SOCOLA -> {
                if (intrinsic.id == 14) {
                    player.nPoint.dameAfter = intrinsic.param1;
                }
            }
            case Skill.TROI -> {
                if (intrinsic.id == 22) {
                    player.nPoint.dameAfter = intrinsic.param1;
                }
            }
        }
        if (deductMana) {
            setMpAffterUseSkill(player);
        }
        setLastTimeUseSkill(player, skillId);
    }

    private void setMpAffterUseSkill(Player player) {
        if (player.playerSkill.skillSelect != null) {
            switch (player.playerSkill.skillSelect.template.manaUseType) {
                case 0 -> {
                    if (player.nPoint.mp >= player.playerSkill.skillSelect.getManaUse()) {
                        player.nPoint.setMp(player.nPoint.mp - player.playerSkill.skillSelect.getManaUse());
                    }
                }
                case 1 -> {
                    long mpUse = player.nPoint.mpMax * (long) player.playerSkill.skillSelect.getManaUse() / 100;
                    if (player.nPoint.mp >= mpUse) {
                        player.nPoint.setMp(player.nPoint.mp - mpUse);
                    }
                }
                case 2 ->
                    player.nPoint.setMp(0);
            }
            PlayerService.gI().sendInfoHpMpMoney(player);
        }
    }

    private void setLastTimeUseSkill(Player player, int skillId) {
        Intrinsic intrinsic = player.playerIntrinsic.intrinsic;
        int subTimeParam = 0;
        switch (skillId) {
            case Skill.TRI_THUONG -> {
                if (intrinsic.id == 10) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.THAI_DUONG_HA_SAN -> {
                if (intrinsic.id == 3) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.QUA_CAU_KENH_KHI -> {
                if (intrinsic.id == 4) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.KHIEN_NANG_LUONG -> {
                if (intrinsic.id == 5 || intrinsic.id == 15 || intrinsic.id == 20) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.MAKANKOSAPPO -> {
                if (intrinsic.id == 11) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.DE_TRUNG -> {
                if (intrinsic.id == 12) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.TU_SAT -> {
                if (intrinsic.id == 19) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.HUYT_SAO -> {
                if (intrinsic.id == 21) {
                    subTimeParam = intrinsic.param1;
                }
            }
            case Skill.MASENKO -> {
                if (intrinsic.id == 9) {
                    subTimeParam = intrinsic.param1;
                }
                if (player.setClothes.nail == 4) {
                    subTimeParam = subTimeParam + 20; // Nếu nail = 4, cộng thêm 20
                }

                if (player.setClothes.nail == 5) {
                    subTimeParam = subTimeParam + 50; // Nếu nail = 5, cộng thêm 50
                }
            }
        }
        Skill selected = player.playerSkill.skillSelect;
        long now = System.currentTimeMillis();
        selected.lastTimeUseThisSkill = now - 1;
        int coolDown = selected.getCooldown();
        if (subTimeParam != 0) {
            EffectSkillService.gI().setIntrinsic(player, skillId, coolDown, now - ((long) coolDown * subTimeParam / 100));
        }
        if (player.isPl()) {
            Service.gI().sendTimeSkill(player, selected);
        }
    }

    private boolean canHsPlayer(Player player, Player plTarget) {
        if (plTarget == null) {
            return false;
        }
        if (plTarget.isBoss) {
            return false;
        }
        if (plTarget.typePk == ConstPlayer.PK_ALL) {
            return false;
        }
        if (plTarget.typePk == ConstPlayer.PK_PVP) {
            return false;
        }
        if (player.cFlag != 0) {
            if (plTarget.cFlag != 0 && plTarget.cFlag != player.cFlag) {
                return false;
            }
        } else {
            return plTarget.cFlag == 0;
        }
        return true;
    }

    public boolean canAttackPlayer(Player p1, Player p2) {
        if (p1.isDie() || p2.isDie()) {
            return false;
        }

        return canAttackPlayer2(p1, p2);
    }

    /** Direct and delayed effects respect village flags and managed tournament pairings. */
    public static boolean canAffectVillageTarget(Player attacker, Player target) {
        Player source = playerOwner(attacker);
        Player victim = playerOwner(target);
        AiTournamentMatch tournament = tournamentMatch(source, victim);
        if (tournament != null) {
            return canAffectTournamentTarget(tournament, attacker, target, source, victim);
        }
        if (source == null || victim == null || !source.isPl() || !victim.isPl()) {
            return true;
        }
        if (isTournamentPlayer(source) || isTournamentPlayer(victim)) {
            return false;
        }
        boolean sameZone = attacker.zone != null && attacker.zone == target.zone;
        return (!isVillageBot(source) || sameZone && AiCombat.canAttackInVillage(source, victim))
                && (!isVillageBot(victim) || sameZone && AiCombat.canAttackInVillage(victim, source));
    }

    private static boolean isVillageBot(Player player) {
        return player.getSession() instanceof AiPlayerSession session && session.isVillagePvp();
    }

    private static boolean canReflectVillageDamage(Player attacker, Player defender) {
        Player source = playerOwner(attacker);
        Player victim = playerOwner(defender);
        AiTournamentMatch tournament = tournamentMatch(source, victim);
        if (tournament != null) {
            return canAffectTournamentTarget(tournament, attacker, defender, source, victim);
        }
        if (source == null || victim == null || !source.isPl() || !victim.isPl()) {
            return true;
        }
        if (isTournamentPlayer(source) || isTournamentPlayer(victim)) {
            return false;
        }
        if (!isVillageBot(source) && !isVillageBot(victim)) {
            return true;
        }
        // Reflection belongs to the admitted hit even if the defender died from it.
        return attacker.zone != null && attacker.zone == defender.zone && source.zone == victim.zone
                && Service.isPublicPvpFlag(source.cFlag) && Service.isPublicPvpFlag(victim.cFlag);
    }

    private static Player playerOwner(Player player) {
        return player instanceof Pet pet ? pet.master : player;
    }

    private static boolean isTournamentPlayer(Player player) {
        return player != null && player.getSession() instanceof AiPlayerSession session && session.isTournament();
    }

    public static boolean canShareTournamentBenefit(Player first, Player second) {
        Player source = playerOwner(first);
        Player target = playerOwner(second);
        return source == target || tournamentMatch(source, target) == null
                && !isTournamentPlayer(source) && !isTournamentPlayer(target);
    }

    private static AiTournamentMatch tournamentMatch(Player first, Player second) {
        if (first != null && first.pvp instanceof AiTournamentMatch match) {
            return match;
        }
        return second != null && second.pvp instanceof AiTournamentMatch match ? match : null;
    }

    private static boolean canAffectTournamentTarget(AiTournamentMatch match, Player attacker, Player target,
            Player source, Player victim) {
        return attacker != null && target != null && attacker.zone != null && attacker.zone == target.zone
                && match.allows(source, victim);
    }

    public boolean canAttackPlayer2(Player p1, Player p2) {

        if (p1.isNewPet || p2.isNewPet || (p1 instanceof NonInteractiveNPC) || (p2 instanceof NonInteractiveNPC)) {
            return false;
        }

        Player source = playerOwner(p1);
        Player victim = playerOwner(p2);
        AiTournamentMatch tournament = tournamentMatch(source, victim);
        if (tournament != null) {
            return canAffectTournamentTarget(tournament, p1, p2, source, victim);
        }
        if (source != null && victim != null && source.isPl() && victim.isPl()
                && (isTournamentPlayer(source) || isTournamentPlayer(victim) || isVillageBot(source) || isVillageBot(victim))) {
            return canAffectVillageTarget(p1, p2);
        }

        if (p1.typePk == ConstPlayer.PK_ALL || p2.typePk == ConstPlayer.PK_ALL) {
            return true;
        }
        if (p1.isPl() && p2.isPl() && (p1.idMark != null && p1.idMark.getKillCharId() == p2.id
                || p2.idMark != null && p2.idMark.getKillCharId() == p1.id)) {
            return true;
        }
        if ((p1.cFlag != 0 && p2.cFlag != 0)
                && (p1.cFlag == 8 || p2.cFlag == 8 || p1.cFlag != p2.cFlag)) {
            return true;
        }
        if (p1.pvp == null || p2.pvp == null) {
            return false;
        }
        return p1.pvp.isInPVP(p2) || p2.pvp.isInPVP(p1);
    }

    private void sendPlayerAttackMob(Player plAtt, Mob mob) {
        Message msg = null;
        try {
            msg = new Message(54);
            msg.writer().writeInt((int) plAtt.id);
            msg.writer().writeByte(plAtt.playerSkill.skillSelect.skillId);
            msg.writer().writeByte(mob.id);
            Service.gI().sendMessAllPlayerInMap(plAtt, msg);
        } catch (IOException e) {
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    public void selectSkill(Player player, int skillId) {
        for (Skill skill : player.playerSkill.skills) {
            if (skill.skillId != -1 && skill.template.id == skillId) {
                player.playerSkill.skillSelect = skill;
                break;
            }
        }
    }
}
