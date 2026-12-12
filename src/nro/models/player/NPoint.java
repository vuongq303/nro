package nro.models.player;

import nro.models.boss.sieu_hang.SuperRank;
import nro.models.radar.Card;
import nro.models.radar.OptionCard;
import nro.models.consts.ConstPlayer;
import nro.models.consts.ConstRatio;
import nro.models.intrinsic.Intrinsic;
import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.item.ItemTime;
import nro.models.skill.Skill;
import nro.models.server.Manager;
import nro.models.services.EffectSkillService;
import nro.models.services.ItemService;
import nro.models.map.service.MapService;
import nro.models.services.PlayerService;
import nro.models.services.Service;
import nro.models.services.TaskService;
import nro.models.utils.Logger;
import nro.models.utils.SkillUtil;
import nro.models.utils.Util;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import lombok.Setter;
import nro.models.mob.Mob;
import nro.models.player_badges.BagesTemplate;
import static nro.models.player_badges.BagesTemplate.sendListItemOption;
import nro.models.utils.TimeUtil;

/**
 *
 * @author By Mr Blue
 *
 */
public class NPoint {

    public static final byte MAX_LIMIT = 10;
    public static final long MAX_POWER = 100_000_000_000L;
    private static final int MAX_DAMAGE_REDUCTION_PERCENT = 90;
    private static final int MOB_DISGUISE_REDUCTION_PERCENT = 20;
    private static final long[] CRITICAL_UPGRADE_COSTS = {
        50_000_000L, 250_000_000L, 1_250_000_000L, 5_000_000_000L, 15_000_000_000L,
        30_000_000_000L, 45_000_000_000L, 60_000_000_000L, 75_000_000_000L, 90_000_000_000L,
        110_000_000_000L, 130_000_000_000L, 150_000_000_000L, 170_000_000_000L, 170_000_000_000L
    };

    @Setter
    private Player player;
    long timeXinbatoBuff;

    public NPoint(Player player) {
        this.player = player;
        this.tlHp = new ArrayList<>();
        this.tlMp = new ArrayList<>();
        this.tlDef = new ArrayList<>();
        this.tlDame = new ArrayList<>();
        this.tlDameAttMob = new ArrayList<>();
        this.tlTNSM = new ArrayList<>();
        this.tlDameCrit = new ArrayList<>();
    }

    public boolean isCrit;
    public boolean isCrit100;
    public boolean isCritTele;

    private Intrinsic intrinsic;
    private int percentDameIntrinsic;
    private int worldCupParts;
    public int dameAfter;

    /*-----------------------Chỉ số cơ bản------------------------------------*/
    public byte numAttack;
    public short stamina, maxStamina;

    public byte limitPower;
    public long power;
    public long tiemNang;

    public int hp, hpMax, hpg;
    public int mp, mpMax, mpg;
    public int dame, dameg;
    public int def, defg;
    public int crit, critg, critdragon;
    public byte speed = 8;

    public boolean teleport;

    public boolean khangTDHS;

    /**
     * Chỉ số cộng thêm
     */
    public long hpAdd, mpAdd, dameAdd, defAdd;
    public int critAdd, hpHoiAdd, mpHoiAdd;

    /**
     * //+#% sức đánh chí mạng
     */
    public List<Integer> tlDameCrit;
    public int tlSDCM;

    /**
     * Tỉ lệ hp, mp cộng thêm
     */
    public List<Integer> tlHp, tlMp;

    /**
     * Tỉ lệ giáp cộng thêm
     */
    public List<Integer> tlDef;

    /**
     * Tỉ lệ sức đánh/ sức đánh khi đánh quái
     */
    public List<Integer> tlDame, tlDameAttMob;

    /**
     * Lượng hp, mp hồi mỗi 30s, mp hồi cho người khác
     */
    public int hpHoi, mpHoi, mpHoiCute;

    /**
     * Tỉ lệ hp, mp hồi cộng thêm
     */
    public short tlHpHoi, tlMpHoi;

    /**
     * Tỉ lệ hp, mp hồi bản thân và đồng đội cộng thêm
     */
    public short tlHpHoiBanThanVaDongDoi, tlMpHoiBanThanVaDongDoi;

    /**
     * Tỉ lệ hút hp, mp khi đánh, hp khi đánh quái
     */
    public short tlHutHp, tlHutMp, tlHutHpMob;

    /**
     * Tỉ lệ hút hp, mp xung quanh mỗi 5s
     */
    public short tlHutHpMpXQ;

    /**
     * Tỉ lệ phản sát thương
     */
    public short tlPST;

    /**
     * Tỉ lệ tiềm năng sức mạnh
     */
    public List<Integer> tlTNSM;

    /**
     * Tỉ lệ vàng cộng thêm
     */
    public short tlGold;

    /**
     * Tỉ lệ né đòn
     */
    public int tlNeDon;

    public short tlBom;

    public int tlGiap;

    public int tlxgcc;

    public int tlxgc;

    public int tlchinhxac;

    private boolean mobDisguise;
    private int lowKiDamageReduction;
    private int criticalResistance;
    private final int[] raceDamageReduction = new int[3];
    private record Protection(long reduction, int flatArmor, int dodge, int lowKiReduction, int criticalResistance,
            int blastAbsorption, boolean mobDisguise, int[] raceReduction) {
        private static final Protection EMPTY = new Protection(0, 0, 0, 0, 0, 0, false, new int[3]);
    }
    private volatile Protection protection = Protection.EMPTY;

    public short tlTNSMPet;
    public short xChuong;

    public short setltdb;
    public short setTinhAn;
    public short setNhatAn;
    public short setNguyetAn;

    /**
     * Tỉ lệ sức đánh đẹp cộng thêm cho bản thân và người xung quanh
     */
    public int tlSexyDame;

    /**
     * Tỉ lệ giảm sức đánh
     */
    public short tlSubSD;
    private boolean halvesCombatStats;

    public int voHieuChuong;

    /*------------------------Effect skin-------------------------------------*/
    public Item trainArmor;
    public boolean wearingTrainArmor;

    public boolean wearingVoHinh;
    public boolean isKhongLanh;
    public boolean islinhthuydanhbac;
    public boolean isTinhAn;
    public boolean isNhatAn;
    public boolean isNguyetAn;
    public boolean isTanHinh;
    public boolean isHoaDa;
    public boolean isLamCham;
    public boolean isDoSPL;
    public boolean isThoBulma;

    public short tlHpGiamODo;

    public boolean isGogeta;

    public int tlSpeed;

    public int levelBT;

    public int tlNeDonBuffXinbato = 0;

    /*-------------------------------------------------------------------------*/
    /**
     * Tính toán mọi chỉ số sau khi có thay đổi
     */
    public void calPoint() {
        if (this.player.pet != null) {
            this.player.pet.nPoint.setPointWhenWearClothes(true);
        }
        this.setPointWhenWearClothes(true);
    }

    public record VitalLimits(int hp, int mp) {
    }

    public VitalLimits previewPetVitals(int baseHp, int baseMp) {
        if (!player.isPet) throw new IllegalStateException("Expected a disciple.");
        NPoint preview = new NPoint(player);
        preview.hpg = baseHp;
        preview.mpg = baseMp;
        // Equipped stats read these values from the preceding calculation.
        preview.mpMax = mpMax;
        preview.isGogeta = isGogeta;
        preview.isNhatAn = isNhatAn;
        preview.isNguyetAn = isNguyetAn;
        preview.setPointWhenWearClothes(false);
        return new VitalLimits(preview.hpMax, preview.mpMax);
    }

    public int getRealTlNeDon() {
        return (int) Math.max(0, Math.min(90, dodgeWithBuff()));
    }

    private long dodgeWithBuff() {
        return (long) protection.dodge() + Math.max(0, tlNeDonBuffXinbato);
    }

    private static int incomingSkill(Player attacker) {
        Skill selected = attacker == null || attacker.playerSkill == null ? null : attacker.playerSkill.skillSelect;
        return selected == null || selected.template == null ? -1 : selected.template.id;
    }

    private static boolean isDirectAttackSkill(int skill) {
        return switch (skill) {
            case Skill.KAMEJOKO, Skill.MASENKO, Skill.ANTOMIC, Skill.DRAGON, Skill.DEMON, Skill.GALICK,
                    Skill.LIEN_HOAN, Skill.KAIOKEN, Skill.QUA_CAU_KENH_KHI, Skill.MAKANKOSAPPO, Skill.DICH_CHUYEN_TUC_THOI -> true;
            default -> false;
        };
    }

    public boolean dodgesAttack(Player attacker, boolean isMobAttack) {
        long chance = dodgeWithBuff();
        int skill = incomingSkill(attacker);
        if (!isMobAttack && skill != -1) {
            chance = isDirectAttackSkill(skill) ? chance - attacker.nPoint.tlchinhxac : 0;
        }
        return Util.isTrue((int) Math.max(0, Math.min(90, chance)), 100);
    }

    public boolean preventsMobAggro() {
        return protection.mobDisguise();
    }

    public int getDamageReductionPercent() {
        return clampDamageReduction(protection.reduction());
    }

    public int getBlastAbsorption() {
        return protection.blastAbsorption();
    }

    private static int clampDamageReduction(long rate) {
        return (int) Math.max(0, Math.min(MAX_DAMAGE_REDUCTION_PERCENT, rate));
    }

    public long mitigateDamage(long damage, Player attacker, boolean piercing, boolean isMobAttack) {
        if (damage <= 0) {
            return 0;
        }
        ItemTime itemTime = player.itemTime;
        int skill = incomingSkill(attacker);
        Protection defense = protection;
        if (!piercing) {
            if (isMobAttack) {
                damage = damageAfterMobBuffs(damage, itemTime);
                if (damage == 0) {
                    return 0;
                }
            }
            int penetration = isMobAttack || attacker == null ? 0 : switch (skill) {
                case Skill.KAMEJOKO, Skill.MASENKO, Skill.ANTOMIC -> attacker.nPoint.tlxgc;
                case Skill.DRAGON, Skill.DEMON, Skill.GALICK, Skill.LIEN_HOAN, Skill.KAIOKEN -> attacker.nPoint.tlxgcc;
                default -> 0;
            };
            long rate = Math.max(0, defense.reduction() - Math.max(0, penetration));
            if (mpMax > 0 && (long) mp * 5 < mpMax) {
                rate += defense.lowKiReduction();
            }
            if (!isMobAttack && attacker != null && (!attacker.isBoss || attacker instanceof SuperRank)
                    && attacker.gender >= 0 && attacker.gender < defense.raceReduction().length) {
                rate += defense.raceReduction()[attacker.gender];
            }
            damage -= percentOf(damage, clampDamageReduction(rate));
            damage = Math.max(1, damage - Math.max(0, defense.flatArmor()));
        }
        if (itemTime != null && (isMobAttack || !piercing && isDirectAttackSkill(skill))) {
            if (itemTime.isUseGiapXen2) {
                damage = percentOf(damage, 40);
            } else if (itemTime.isUseGiapXen) {
                damage /= 2;
            }
        }
        return Math.max(1, damage);
    }

    private long damageAfterMobBuffs(long damage, ItemTime itemTime) {
        long now = System.currentTimeMillis();
        if (player.charms != null && player.charms.tdDaTrau > now) {
            damage /= 2;
        }
        if (player instanceof Pet pet && pet.master != null && pet.master.charms != null
                && pet.master.charms.tdDeTu > now) {
            damage /= 2;
        }
        if (player.satellite != null && player.satellite.isDefend) {
            damage -= damage / 5;
        }
        if (itemTime != null && itemTime.isUseCMS) {
            damage = damage / 10 + (damage % 10 >= 5 ? 1 : 0);
        }
        return damage;
    }

    private static int addProtection(int current, int value) {
        return (int) Math.min(Integer.MAX_VALUE, (long) current + Math.max(0, value));
    }

    private void addDamageReductionOption(int id, int value) {
        switch (id) {
            case 82 -> mobDisguise = true;
            case 94 -> tlGiap = addProtection(tlGiap, value);
            case 157 -> lowKiDamageReduction = addProtection(lowKiDamageReduction, value);
            case 191 -> criticalResistance = addProtection(criticalResistance, value);
            case 198, 199, 200 -> {
                int race = id - 198;
                raceDamageReduction[race] = addProtection(raceDamageReduction[race], value);
            }
        }
    }

    private synchronized void setPointWhenWearClothes(boolean applyToPlayer) {
        resetPoint();
        if (this.player.rewardBlackBall.timeOutOfDateReward[2] > System.currentTimeMillis()) {
            tlHutHp += RewardBlackBall.R3S_1;
        }
        if (this.player.rewardBlackBall.timeOutOfDateReward[3] > System.currentTimeMillis()) {
            tlPST += RewardBlackBall.R4S_2;
        }
        if (this.player.rewardBlackBall.timeOutOfDateReward[4] > System.currentTimeMillis()) {
            tlDameCrit.add(RewardBlackBall.R5S_1);
            tlSDCM += RewardBlackBall.R5S_1;
        }
        if (this.player.rewardBlackBall.timeOutOfDateReward[6] > System.currentTimeMillis()) {
            tlNeDon += RewardBlackBall.R7S_1;
        }
        // Lấy tất cả option danh hiệu
        List<Item.ItemOption> options = BagesTemplate.sendListItemOption(player);

        for (Item.ItemOption opt : options) {
            if (opt.optionTemplate.id == 5 || opt.optionTemplate.id == 108) {
                addOption(opt);
            }
        }

        Card card = player.Cards.stream().filter(r -> r != null && r.Used == 1).findFirst().orElse(null);
        if (card != null) {
            for (OptionCard io : card.Options) {
                if (io.active == card.Level || (card.Level == -1 && io.active == 0)) {
                    switch (io.id) {
                        case 0: //Tấn công +#
                            this.dameAdd += io.param;
                            break;
                        case 2: //HP, KI+#000
                            this.hpAdd += io.param * 1000L;
                            this.mpAdd += io.param * 1000L;
                            break;
                        case 3:// vô hiệu chưởng
                            this.voHieuChuong += io.param;
                            break;
                        case 5: //+#% sức đánh chí mạng
                            this.tlDameCrit.add(io.param);
                            this.tlSDCM = addProtection(this.tlSDCM, io.param);
                            break;
                        case 6: //HP+#
                            this.hpAdd += io.param;
                            break;
                        case 7: //KI+#
                            this.mpAdd += io.param;
                            break;
                        case 8: //Hút #% HP, KI xung quanh mỗi 5 giây
                            this.tlHutHpMpXQ += io.param;
                            break;
                        case 14, 192: //Chí mạng+#%
                            this.critAdd = addProtection(this.critAdd, io.param);
                            break;
                        case 16: // Speed
                        case 114:
                        case 148:
                            this.tlSpeed += io.param;
                            break;
                        case 18: //Chinh xac
                            this.tlchinhxac = addProtection(this.tlchinhxac, io.param);
                            break;
                        case 19: //Tấn công+#% khi đánh quái
                            this.tlDameAttMob.add(io.param);
                            break;
                        case 22: //HP+#K
                            this.hpAdd += io.param * 1000L;
                            break;
                        case 23: //MP+#K
                            this.mpAdd += io.param * 1000L;
                            break;
                        case 27: //+# HP/30s
                            this.hpHoiAdd += io.param;
                            break;
                        case 28: //+# KI/30s
                            this.mpHoiAdd += io.param;
                            break;
                        case 33: //dịch chuyển tức thời
                            this.teleport = true;
                            break;
                        case 34:
                            this.setTinhAn += 1;
                            break;
                        case 35:
                            this.setNguyetAn += 1;
                            break;
                        case 36:
                            this.setNhatAn += 1;
                            break;
                        case 47: //Giáp+#
                            this.defAdd += io.param;
                            break;
                        case 48: //HP/KI+#
                            this.hpAdd += io.param;
                            this.mpAdd += io.param;
                            break;
                        case 49: //Tấn công+#%
                        case 50: //Sức đánh+#%
                            this.tlDame.add(io.param);
                            break;
                        case 77: //HP+#%
                            this.tlHp.add(io.param);
                            break;
                        case 80: //HP+#%/30s
                            this.tlHpHoi += io.param;
                            break;
                        case 81: //MP+#%/30s
                            this.tlMpHoi += io.param;
                            break;
                        case 88: //Cộng #% exp khi đánh quái
                            this.tlTNSM.add(io.param);
                            break;
                        case 82, 94, 157, 191, 198, 199, 200:
                            addDamageReductionOption(io.id, io.param);
                            break;
                        case 95: //Biến #% tấn công thành HP
                            this.tlHutHp += io.param;
                            break;
                        case 96: //Biến #% tấn công thành MP
                            this.tlHutMp += io.param;
                            break;
                        case 97: //Phản #% sát thương
                            this.tlPST += io.param;
                            break;
                        case 98: //Xuyen giap chuong
                            this.tlxgc = addProtection(this.tlxgc, io.param);
                            break;
                        case 99: //Xuyen giap can chien
                            this.tlxgcc = addProtection(this.tlxgcc, io.param);
                            break;
                        case 100: //+#% vàng từ quái
                            this.tlGold += io.param;
                            break;
                        case 101: //+#% TN,SM
                            this.tlTNSM.add(io.param);
                            break;
                        case 103: //KI +#%
                            this.tlMp.add(io.param);
                            break;
                        case 104: //Biến #% tấn công quái thành HP
                            this.tlHutHpMob += io.param;
                            break;
                        case 105: //Vô hình khi không đánh quái và boss
                            this.wearingVoHinh = true;
                            break;
                        case 106: //Không ảnh hưởng bởi cái lạnh
                            this.isKhongLanh = true;
                            break;
                        case 111:
                        case 108: //#% Né đòn
                            this.tlNeDon = addProtection(this.tlNeDon, io.param);
                            break;
                        case 109: //Hôi, giảm #% HP
                            this.tlHpGiamODo += io.param;
                            break;
                        case 116: //Kháng thái dương hạ san
                            this.khangTDHS = true;
                            break;
                        case 226:
                        case 117: //Đẹp +#% SĐ cho mình và người xung quanh
                            if (io.param > this.tlSexyDame) {
                                this.tlSexyDame = io.param;
                            }
                            break;
                        case 147: //+#% sức đánh
                            this.tlDame.add(io.param);
                            break;
                        case 155: //Giảm 50% sức đánh, HP, KI và +#% SM, TN, vàng từ quái
                            this.halvesCombatStats = true;
                            this.tlTNSM.add(io.param);
                            this.tlGold += io.param;
                            break;
                        case 162: //Cute hồi #% KI/s bản thân và xung quanh
                            this.mpHoiCute += io.param;
                            break;
                        case 173: //Phục hồi #% HP và KI cho đồng đội
                            this.tlHpHoiBanThanVaDongDoi += io.param;
                            this.tlMpHoiBanThanVaDongDoi += io.param;
                            break;
                        case 211:
                            this.setltdb += 1;
                            break;
                        case 153: //% phát nổ sau khi chết
                            this.tlBom += io.param;
                            break;
                    }
                }
            }
        }

        // Bông tai cấp 2
        if (this.player.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2) {
            this.player.inventory.itemsBag.stream()
                    .filter(it -> it.isNotNullItem() && it.template.id == 921)
                    .findFirst()
                    .ifPresent(btc2 -> {
                        for (ItemOption io : btc2.itemOptions) {
                            addOption(io);
                            if (io.optionTemplate.id == 72) {
                                this.levelBT = io.param;
                            }
                        }
                    });
        }
        if (this.player.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3) {
            this.player.inventory.itemsBag.stream()
                    .filter(it -> it.isNotNullItem() && it.template.id == 1819)
                    .findFirst()
                    .ifPresent(btc3 -> {
                        for (ItemOption io : btc3.itemOptions) {
                            addOption(io);
                            if (io.optionTemplate.id == 72) {
                                this.levelBT = io.param;
                            }
                        }
                    });
        }

        worldCupParts = 0;
        for (Item item : new ArrayList<>(this.player.inventory.itemsBody)) {
            if (item != null && item.isNotNullItem()) {
                switch (item.template.id) {
                    case 966:
                    case 982:
                    case 983:
                    case 883:
                    case 904:
                        worldCupParts++;
                }
                if (item.template.id >= 592 && item.template.id <= 594) {
                    teleport = true;
                }
                for (ItemOption io : item.itemOptions) {
                    addOption(io);
                }
            }
        }
        if (applyToPlayer) player.setClothes.worldcup = (byte) worldCupParts;
        setDameTrainArmor();
        setBasePoint();
        setOutfitFusion();
        setSpeed();
    }

    private void addOption(ItemOption io) {
        switch (io.optionTemplate.id) {
            case 0: //Tấn công +#
                this.dameAdd += io.param;
                break;
            case 2: //HP, KI+#000
                this.hpAdd += io.param * 1000L;
                this.mpAdd += io.param * 1000L;
                break;
            case 3:// vô hiệu chưởng
                this.voHieuChuong += io.param;
                break;
            case 5: //+#% sức đánh chí mạng
                this.tlDameCrit.add(io.param);
                this.tlSDCM = addProtection(this.tlSDCM, io.param);
                break;
            case 6: //HP+#
                this.hpAdd += io.param;
                break;
            case 7: //KI+#
                this.mpAdd += io.param;
                break;
            case 8: //Hút #% HP, KI xung quanh mỗi 5 giây
                this.tlHutHpMpXQ += io.param;
                break;
            case 14, 192: //Chí mạng+#%
                this.critAdd = addProtection(this.critAdd, io.param);
                break;
            case 16: // Speed
            case 114:
            case 148:
                this.tlSpeed += io.param;
                break;
            case 18: //Chinh xac
                this.tlchinhxac = addProtection(this.tlchinhxac, io.param);
                break;
            case 19: //Tấn công+#% khi đánh quái
                this.tlDameAttMob.add(io.param);
                break;
            case 22: //HP+#K
                this.hpAdd += io.param * 1000L;
                break;
            case 23: //MP+#K
                this.mpAdd += io.param * 1000L;
                break;
            case 24: //Làm chậm
                this.isLamCham = true;
                break;
            case 25: //Tàn hình
                this.isTanHinh = true;
                break;
            case 26: //Hóa đá
                this.isHoaDa = true;
                break;
            case 27: //+# HP/30s
                this.hpHoiAdd += io.param;
                break;
            case 28: //+# KI/30s
                this.mpHoiAdd += io.param;
                break;
            case 33: //dịch chuyển tức thời
                this.teleport = true;
                break;
            case 34:
                this.setTinhAn += 1;
                break;
            case 35:
                this.setNguyetAn += 1;
                break;
            case 36:
                this.setNhatAn += 1;
                break;
            case 47: //Giáp+#
                this.defAdd += io.param;
                break;
            case 48: //HP/KI+#
                this.hpAdd += io.param;
                this.mpAdd += io.param;
                break;
            case 49: //Tấn công+#%
            case 50: //Sức đánh+#%
                this.tlDame.add(io.param);
                break;
            case 77: //HP+#%
                this.tlHp.add(io.param);
                break;
            case 80: //HP+#%/30s
                this.tlHpHoi += io.param;
                break;
            case 81: //MP+#%/30s
                this.tlMpHoi += io.param;
                break;
            case 88: //Cộng #% exp khi đánh quái
                this.tlTNSM.add(io.param);
                break;
            case 82, 94, 157, 191, 198, 199, 200:
                addDamageReductionOption(io.optionTemplate.id, io.param);
                break;
            case 95: //Biến #% tấn công thành HP
                this.tlHutHp += io.param;
                break;
            case 96: //Biến #% tấn công thành MP
                this.tlHutMp += io.param;
                break;
            case 97: //Phản #% sát thương
                this.tlPST += io.param;
                break;
            case 98: //Xuyen giap chuong
                this.tlxgc = addProtection(this.tlxgc, io.param);
                break;
            case 99: //Xuyen giap can chien
                this.tlxgcc = addProtection(this.tlxgcc, io.param);
                break;
            case 100: //+#% vàng từ quái
                this.tlGold += io.param;
                break;
            case 101: //+#% TN,SM
                this.tlTNSM.add(io.param);
                break;
            case 103: //KI +#%
                this.tlMp.add(io.param);
                break;
            case 104: //Biến #% tấn công quái thành HP
                this.tlHutHpMob += io.param;
                break;
            case 105: //Vô hình khi không đánh quái và boss
                this.wearingVoHinh = true;
                break;
            case 106: //Không ảnh hưởng bởi cái lạnh
                this.isKhongLanh = true;
                break;
            case 111:
            case 108: //#% Né đòn
                this.tlNeDon = addProtection(this.tlNeDon, io.param);
                break;
            case 109: //Hôi, giảm #% HP
                this.tlHpGiamODo += io.param;
                break;
            case 110: //Do spl
                this.isDoSPL = true;
                break;
            case 116: //Kháng thái dương hạ san
                this.khangTDHS = true;
                break;
            case 226:
            case 117: //Đẹp +#% SĐ cho mình và người xung quanh
                if (io.param > this.tlSexyDame) {
                    this.tlSexyDame = io.param;
                }
                break;
            case 147: //+#% sức đánh
                this.tlDame.add(io.param);
                break;
            case 155: //Giảm 50% sức đánh, HP, KI và +#% SM, TN, vàng từ quái
                this.halvesCombatStats = true;
                this.tlTNSM.add(io.param);
                this.tlGold += io.param;
                break;
            case 162: //Cute hồi #% KI/s bản thân và xung quanh
                this.mpHoiCute += io.param;
                break;
            case 159: // x chưởng
                this.xChuong = (short) io.param;
                break;
            case 160: // TNSM PET;
                this.tlTNSMPet += io.param;
                break;
            case 173: //Phục hồi #% HP và KI cho đồng đội
                this.tlHpHoiBanThanVaDongDoi += io.param;
                this.tlMpHoiBanThanVaDongDoi += io.param;
                break;
            case 211:
                this.setltdb += 1;
                break;
            case 153: //% phát nổ sau khi chết
                this.tlBom += io.param;
                break;
        }
    }

    private void setSpeed() {
        if (player.isPl()) {
            speed = (byte) (8 + 8 * (tlSpeed / 100));
        }
    }

    private void setOutfitFusion() {
        if (this.player.inventory.itemsBody.size() < 6 || this.player.pet == null || this.player.pet.inventory.itemsBody.size() < 6) {
            return;
        }
        Item skin = this.player.inventory.itemsBody.get(5);
        Item pskin = this.player.pet.inventory.itemsBody.get(5);
        if (skin.isNotNullItem() && pskin.isNotNullItem()) {
            this.isGogeta = skin.template.id == 2133 && pskin.template.id == 2134 || skin.template.id == 2134 && pskin.template.id == 2133;
        } else {
            this.isGogeta = false;
        }
    }

    private void setDameTrainArmor() {
        if (!this.player.isPet && !this.player.isBot && !this.player.isBoss) {
            if (this.player.inventory.itemsBody.size() < 7) {
                return;
            }
            try {
                Item gtl = this.player.inventory.itemsBody.get(6);
                if (gtl.isNotNullItem()) {
                    this.wearingTrainArmor = true;
                    this.player.inventory.trainArmor = gtl;
                    this.tlSubSD += ItemService.gI().getPercentTrainArmor(gtl);
                } else {
                    if (this.player.inventory.trainArmor == null) {
                        gtl = this.player.inventory.itemsBag.stream().filter(item -> item.isNotNullItem() && item.template.type == 32 && item.itemOptions != null
                                && item.itemOptions.stream().filter(io -> io.optionTemplate.id == 9 && io.param > 0).findFirst().orElse(null) != null).findFirst().orElse(null);
                        if (gtl == null) {
                            return;
                        }
                        this.player.inventory.trainArmor = gtl;
                    }
                    this.wearingTrainArmor = false;
                    for (Item.ItemOption io : this.player.inventory.trainArmor.itemOptions) {
                        if (io.optionTemplate.id == 9 && io.param > 0) {
                            this.tlDame.add(ItemService.gI().getPercentTrainArmor(this.player.inventory.trainArmor));
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                Logger.error("Lỗi get giáp tập luyện " + this.player.name + "\n" + e + "\n");
            }
        }
    }

    public synchronized void setBasePoint() {
        setHpMax();
        setHp();
        setMpMax();
        setMp();
        setDame();
        setDef();
        setCrit();
        setHpHoi();
        setMpHoi();
        setLtdb();
        setThoBulma();
        setTinhNhatNguyetAn();
        // Combat uses the last completed protection values while equipment is being recalculated.
        long reduction = (long) tlGiap + (mobDisguise ? MOB_DISGUISE_REDUCTION_PERCENT : 0);
        protection = new Protection(reduction, def, tlNeDon, lowKiDamageReduction, criticalResistance,
                voHieuChuong, mobDisguise, raceDamageReduction.clone());
    }

    private void setLtdb() {
        this.islinhthuydanhbac = this.setltdb >= 5;
    }

    private void setThoBulma() {
        this.isThoBulma = (this.player.inventory != null && this.player.inventory.itemsBody != null
                && this.player.inventory.itemsBody.size() >= 5 && this.player.inventory.itemsBody.get(5).isNotNullItem()
                && this.player.inventory.itemsBody.get(5).template.id == 584);
    }

    private void setTinhNhatNguyetAn() {
        this.isTinhAn = this.setTinhAn >= 5;
        this.isNhatAn = this.setNhatAn >= 5;
        this.isNguyetAn = this.setNguyetAn >= 5;
    }

    private void setHpHoi() {
        this.hpHoi = this.hpMax / 100;
        this.hpHoi += this.hpHoiAdd;

        if (this.tlHpHoi > 100) {
            this.tlHpHoi = 100;
        } else if (this.tlHpHoi < 0) {
            this.tlHpHoi = 0;
        }

        this.hpHoi += ((long) this.hpMax * this.tlHpHoi / 100);

        if (this.tlHpHoiBanThanVaDongDoi > 100) {
            this.tlHpHoiBanThanVaDongDoi = 100;
        } else if (this.tlHpHoiBanThanVaDongDoi < 0) {
            this.tlHpHoiBanThanVaDongDoi = 0;
        }

        this.hpHoi += ((long) this.hpMax * this.tlHpHoiBanThanVaDongDoi / 100);
    }

    private void setMpHoi() {
        this.mpHoi = this.mpMax / 100;
        this.mpHoi += this.mpHoiAdd;

        if (this.tlMpHoi > 100) {
            this.tlMpHoi = 100;
        } else if (this.tlMpHoi < 0) {
            this.tlMpHoi = 0;
        }

        this.mpHoi += ((long) this.mpMax * this.tlMpHoi / 100);

        if (this.tlMpHoiBanThanVaDongDoi > 100) {
            this.tlMpHoiBanThanVaDongDoi = 100;
        } else if (this.tlMpHoiBanThanVaDongDoi < 0) {
            this.tlMpHoiBanThanVaDongDoi = 0;
        }

        this.mpHoi += (((long) this.mpMax * this.tlMpHoiBanThanVaDongDoi) / 100);
    }

    private void setHpMax() {
        long hpMax = this.hpg + this.hpAdd;

        if (this.tlHp != null) {
            for (Integer tl : new ArrayList<>(this.tlHp)) {
                if (tl != null) {
                    hpMax = addPercent(hpMax, tl);
                }
            }
        }

        // Xử lý set nappa
        if (this.player.setClothes.nappa == 5) {
            hpMax = addPercent(hpMax, 80);
        }

        if (this.player.setClothes.cadicM >= 2) {
            hpMax = addPercent(hpMax, 20);

        }
        // Xử lý set worldcup
        if (worldCupParts == 2) {
            hpMax = addPercent(hpMax, 10);
        }

        // Xử lý rồng xương
        if (player.itemTime != null && player.itemTime.isUseRX) {
            hpMax = addPercent(hpMax, 10);
        }

        // Xử lý set nhật ấn
        if (this.isNhatAn) {
            hpMax = addPercent(hpMax, 15);
        }

        // Xử lý ngọc rồng đen 2 sao
        if (this.player.rewardBlackBall.timeOutOfDateReward[1] > System.currentTimeMillis()) {
            hpMax = addPercent(hpMax, RewardBlackBall.R2S_1);
        }

        // Xử lý khỉ
        if (this.player.effectSkill.isMonkey) {
            if (!this.player.isPet || (this.player.isPet && ((Pet) this.player).status != Pet.FUSION)) {
                int percent = SkillUtil.getPercentHpMonkey(player.effectSkill.levelMonkey);
                hpMax = addPercent(hpMax, percent);
            }
        }
        // Xử lý pet mabư
        if (this.player.isPet && ((Pet) this.player).typePet == 1 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            hpMax = addPercent(hpMax, 0);
        }

        // Xử lý pet Uub
        if (this.player.isPet && ((Pet) this.player).typePet == 2 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            hpMax = addPercent(hpMax, 20);
        }
        // Xử lý pet vageta
        if (this.player.isPet && ((Pet) this.player).typePet == 3 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            hpMax = addPercent(hpMax, 20);
        }
        // Xử lý pet jiren
        if (this.player.isPet && ((Pet) this.player).typePet == 4 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            hpMax = addPercent(hpMax, 20);
        }

        // Xử lý phù
        if (this.player.zone != null && MapService.gI().isMapBlackBallWar(this.player.zone.map.mapId)) {
            hpMax = saturatingMultiply(hpMax, this.player.effectSkin.xHPKI);
        }

        // Xử lý thức ăn 2
        if (this.player.itemTime != null && this.player.itemTime.isEatMeal2 && this.player.itemTime.iconMeal2 == 8062) {
            hpMax = addPercent(hpMax, 5);
        }

        // Xử lý gogeta
        if (this.isGogeta) {
            hpMax = addPercent(hpMax, 10);
        }

        // Phù map mabu
        if (this.player.isPhuHoMapMabu) {
            hpMax = saturatingAdd(hpMax, 1_000_000);
        }

        // Xử lý +hp đệ
        if (this.player.fusion.typeFusion != ConstPlayer.NON_FUSION) {
            hpMax = saturatingAdd(hpMax, this.player.pet.nPoint.hpMax);
        }

        // Xử lý bổ huyết
        if (this.player.itemTime != null && this.player.itemTime.isUseBoHuyet && !this.player.itemTime.isUseBoHuyet2) {
            hpMax = saturatingMultiply(hpMax, 2);
        }

        if (this.player.itemTime != null && this.player.itemTime.isUseNuocMia3) {
            hpMax = saturatingAdd(hpMax, hpMax / 10);  // Tăng 10%
        }

        if (this.player.itemTime != null && this.player.itemTime.isUseNuocMia2) {
            hpMax = saturatingAdd(hpMax, hpMax / 10);  // Tăng 10%
        }

        if (this.player.itemTime != null && this.player.itemTime.isUseNuocMia1) {
            hpMax = saturatingAdd(hpMax, hpMax / 10);  // Tăng 10%
        }

        // Xử lý item sieu cap
        if (this.player.itemTime != null && this.player.itemTime.isUseBoHuyet2) {
            hpMax = percentOf(hpMax, 220);
        }

        // Xử lý huýt sáo
        if (!this.player.isPet || (this.player.isPet && ((Pet) this.player).status != Pet.FUSION)) {
            if (this.player.effectSkill.tiLeHPHuytSao != 0) {
                hpMax = addPercent(hpMax, this.player.effectSkill.tiLeHPHuytSao);
            }
        }

        // Xử lý chibi
        if (this.player.effectSkill != null && this.player.effectSkill.isChibi && this.player.typeChibi == 3) {
            hpMax = saturatingMultiply(hpMax, 2);
        }

        // Xử lý map lạnh
        if (this.player.zone != null && MapService.gI().isMapCold(this.player.zone.map) && !this.isKhongLanh) {
            hpMax /= 2;
        }

        // Lấy tất cả option danh hiệu
        List<Item.ItemOption> options = BagesTemplate.sendListItemOption(player);

        for (Item.ItemOption opt : options) {
            if (opt.optionTemplate.id == 77) {
                hpMax = addPercent(hpMax, opt.param);
            }
        }

        this.hpMax = combatStat(halvesCombatStats ? hpMax / 2 : hpMax);
    }

    private void setHp() {
        this.hp = Math.min(this.hp, this.hpMax);
    }

    private void setMpMax() {
        // Tính toán giới hạn mpMax
        long mpMax = this.mpg + this.mpAdd;

        if (this.tlMp != null) {
            for (Integer tl : new ArrayList<>(this.tlMp)) {
                if (tl != null) {
                    mpMax = addPercent(mpMax, tl);
                }
            }
        }
        if (this.isNguyetAn) {
            mpMax = addPercent(mpMax, 15);
        }

        // Xử lý ngọc rồng đen 6 sao
        if (this.player.rewardBlackBall.timeOutOfDateReward[5] > System.currentTimeMillis()) {
            mpMax = addPercent(mpMax, RewardBlackBall.R6S_1);
        }

        // Xử lý set worldcup
        if (worldCupParts == 2) {
            mpMax = addPercent(mpMax, 10);
        }

        // Xử lý pet Uub
        if (this.player.isPet && ((Pet) this.player).typePet == 2
                && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            mpMax = addPercent(mpMax, 20);
        }
        // xử lý pet beer
        if (this.player.isPet && ((Pet) this.player).typePet == 3
                && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            mpMax = addPercent(mpMax, 20);
        }
        // Xử lý pet jiren
        if (this.player.isPet && ((Pet) this.player).typePet == 4
                && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            mpMax = addPercent(mpMax, 20);
        }

        // Xử lý phù
        if (this.player.zone
                != null && MapService.gI()
                        .isMapBlackBallWar(this.player.zone.map.mapId)) {
            mpMax = saturatingMultiply(mpMax, this.player.effectSkin.xHPKI);
        }

        // Xử lý gogeta
        if (this.isGogeta) {
            mpMax = addPercent(mpMax, 10);
        }

        // Phù map mabu
        if (this.player.isPhuHoMapMabu) {
            mpMax = saturatingAdd(mpMax, 1_000_000);
        }

        // Xử lý rồng xương
        if (player.itemTime != null && player.itemTime.isUseRX) {
            mpMax = addPercent(mpMax, 10);
        }

        // Xử lý hợp thể
        if (this.player.fusion.typeFusion
                != 0) {
            mpMax = saturatingAdd(mpMax, this.player.pet.nPoint.mpMax);
        }

        // Xử lý bổ khí
        if (this.player.itemTime != null && this.player.itemTime.isUseBoKhi && !this.player.itemTime.isUseBoKhi2) {
            mpMax = saturatingMultiply(mpMax, 2);
        }

        // Xử lý item sieu cap
        if (this.player.itemTime != null && this.player.itemTime.isUseBoKhi2) {
            mpMax = percentOf(mpMax, 220);
        }

        // Lấy tất cả option danh hiệu
        List<Item.ItemOption> options = BagesTemplate.sendListItemOption(player);

        for (Item.ItemOption opt : options) {
            if (opt.optionTemplate.id == 103) {
                mpMax = addPercent(mpMax, opt.param);
            }
        }

        this.mpMax = combatStat(halvesCombatStats ? mpMax / 2 : mpMax);
    }

    private void setMp() {
        this.mp = Math.min(this.mp, this.mpMax);
    }

    public int getHP() {
        return Math.min(this.hp, this.hpMax);
    }

    public void setHP(long hp) {
        if (hp > 0) {
            this.hp = (int) (hp <= this.hpMax ? hp : this.hpMax);
        } else {
            player.setDie();
        }
    }

    public int getMP() {
        return Math.min(this.mp, this.mpMax);
    }

    public void setMP(long mp) {
        if (mp > 0) {
            this.mp = (int) (mp <= this.mpMax ? mp : this.mpMax);
        } else {
            this.mp = 0;
        }
    }

    private void setDame() {
        long dame = this.dameg + this.dameAdd;

        if (this.tlDame != null) {
            for (Integer tl : new ArrayList<>(this.tlDame)) {
                if (tl != null) {
                    dame = addPercent(dame, tl);
                }
            }
        }
        // Xử lý pet pic
        if (this.player.isPet && ((Pet) this.player).typePet == 3 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            dame = addPercent(dame, 20);
        }

        // Xử lý pet mabư
        if (this.player.isPet && ((Pet) this.player).typePet == 1 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            dame = addPercent(dame, 0);
        }

        // Xử lý pet Uub
        if (this.player.isPet && ((Pet) this.player).typePet == 2 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            dame = addPercent(dame, 20);
        }
        // Xử lý pet beer
        if (this.player.isPet && ((Pet) this.player).typePet == 3 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            dame = addPercent(dame, 20);
        }
        // Xử lý pet jiren
        if (this.player.isPet && ((Pet) this.player).typePet == 4 && (((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA2 || ((Pet) this.player).master.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA3)) {
            dame = addPercent(dame, 20);
        }

        // Xử lý set tinh ấn
        if (this.isTinhAn) {
            dame = addPercent(dame, 15);
        }

        // Xử lý thức ăn
        if (!this.player.isPet && this.player.itemTime != null && this.player.itemTime.isEatMeal || this.player.isPet && this.player.itemTime != null && ((Pet) this.player).master.itemTime.isEatMeal) {
            dame = addPercent(dame, 10);
        }

        // Xử lý thức ăn 2
        if (this.player.itemTime != null && this.player.itemTime.isEatMeal2 && this.player.itemTime.iconMeal2 == 8060) {
            dame = addPercent(dame, 5);
        }

        if (this.player.setClothes.nail >= 2) {
            this.tlDameCrit.add(10);
            this.tlSDCM += 10;
        }
        // Xử lý thức ăn 2
        if (this.player.itemTime != null && this.player.itemTime.isEatMeal2 && this.player.itemTime.iconMeal2 == 8061) {
            this.tlDameCrit.add(5);
            this.tlSDCM += 5;
        }

        if (this.player.itemTime != null && this.player.itemTime.isUseNuocMia3) {
            this.tlDameCrit.add(10);
            this.tlSDCM += 10;
        }

        // Xử lý cuồng nộ
        if (this.player.itemTime != null && this.player.itemTime.isUseCuongNo && !this.player.itemTime.isUseCuongNo2) {
            dame = saturatingMultiply(dame, 2);
        }
        if (this.player.itemTime != null && this.player.itemTime.isUseNuocMia3) {
            dame = saturatingAdd(dame, dame / 10); // tăng 10%
        }
        if (this.player.itemTime != null && this.player.itemTime.isUseCuongNo2) {
            dame = percentOf(dame, 220);
        }

        // Xử lý ngọc rồng đen 1 sao
        if (this.player.rewardBlackBall.timeOutOfDateReward[0] > System.currentTimeMillis()) {
            dame = addPercent(dame, RewardBlackBall.R1S_2);
        }

        // Xử lý set worldcup
        if (worldCupParts == 2) {
            dame = addPercent(dame, 10);
        }

        // Xử lý gogeta
        if (this.isGogeta) {
            dame = addPercent(dame, 10);
        }

        // Phù map mabu
        if (this.player.isPhuHoMapMabu) {
            dame = saturatingAdd(dame, 10_000);
        }

        // Xử lý rồng xương
        if (player.itemTime != null && player.itemTime.isUseRX) {
            dame = addPercent(dame, 10);
        }

        // Xử lý phù
        if (this.player.zone != null && MapService.gI().isMapBlackBallWar(this.player.zone.map.mapId)) {
            dame = saturatingMultiply(dame, this.player.effectSkin.xDame);
        }

        // Xử lý hợp thể
        if (this.player.fusion.typeFusion != 0) {
            dame = saturatingAdd(dame, this.player.pet.nPoint.dame);
        }

        // Lấy tất cả option danh hiệu
        List<Item.ItemOption> options = BagesTemplate.sendListItemOption(player);

        for (Item.ItemOption opt : options) {
            if (opt.optionTemplate.id == 50) {
                dame = addPercent(dame, opt.param);
            }
        }

        // Xử lý khỉ
        if (this.player.effectSkill.isMonkey) {
            if (!this.player.isPet || (this.player.isPet && ((Pet) this.player).status != Pet.FUSION)) {
                int percent = SkillUtil.getPercentDameMonkey(player.effectSkill.levelMonkey);
                dame = addPercent(dame, percent);
            }
        }
        for (Item.ItemOption opt : options) {
            if (opt.optionTemplate.id == 117) {
                tlSexyDame = addProtection(tlSexyDame, opt.param);
            }
        }

        //Sức đánh đẹp
        dame = addPercent(dame, tlSexyDame);

        // Xử lý giảm dame
        dame = addPercent(dame, -tlSubSD);
        if (halvesCombatStats) {
            dame /= 2;
        }

        // Xử lý map cold
        if (this.player.zone != null && MapService.gI().isMapCold(this.player.zone.map) && !this.isKhongLanh) {
            dame /= 2;
        }

        this.dame = combatStat(dame);
    }

    public void setDame(long dame) {
        if (dame > 0) {
            this.dame = (int) (dame <= this.dame ? dame : this.dame);
        } else {
            this.dame = 0;
        }
    }

    private void setDef() {
        long defense = this.defg * 4L + this.defAdd;
        if (this.player.itemTime != null && this.player.itemTime.isUseNuocMia3) {
            defense = addPercent(defense, 10);
        }
        this.def = combatStat(defense);
    }

    private void setCrit() {
        long critical = (long) this.critg + this.critAdd + this.critdragon;
        //biến khỉ
        if (this.player.effectSkill.isMonkey) {
            critical = 110;
        }
        if (this.player.itemTime != null && this.player.itemTime.isUseNuocMia2) {
            critical += 10;
        }

        if (player.setClothes.thanVuTruKaio >= 2) {
            critical += 20;
        }
        this.crit = combatStat(critical);
    }

    private void resetPoint() {
        this.voHieuChuong = 0;
        this.hpAdd = 0;
        this.mpAdd = 0;
        this.dameAdd = 0;
        this.defAdd = 0;
        this.critAdd = 0;
        this.tlHp.clear();
        this.tlMp.clear();
        this.tlDef.clear();
        this.tlDame.clear();
        this.tlDameCrit.clear();
        this.tlDameAttMob.clear();
        this.tlSDCM = 0;
        this.tlHpHoiBanThanVaDongDoi = 0;
        this.tlMpHoiBanThanVaDongDoi = 0;
        this.hpHoi = 0;
        this.mpHoi = 0;
        this.mpHoiCute = 0;
        this.tlHpHoi = 0;
        this.tlMpHoi = 0;
        this.tlHutHp = 0;
        this.tlHutMp = 0;
        this.tlHutHpMob = 0;
        this.tlHutHpMpXQ = 0;
        this.tlPST = 0;
        this.tlTNSM.clear();
        this.tlDameAttMob.clear();
        this.tlGold = 0;
        this.tlNeDon = 0;
        this.tlBom = 0;
        this.tlGiap = 0;
        this.mobDisguise = false;
        this.lowKiDamageReduction = 0;
        this.criticalResistance = 0;
        Arrays.fill(this.raceDamageReduction, 0);
        this.tlxgcc = 0;
        this.tlxgc = 0;
        this.tlchinhxac = 0;
        this.tlTNSMPet = 0;
        this.xChuong = 0;
        this.setltdb = 0;
        this.setTinhAn = 0;
        this.setNhatAn = 0;
        this.setNguyetAn = 0;
        this.tlSexyDame = 0;
        this.tlSubSD = 0;
        this.halvesCombatStats = false;
        this.tlHpGiamODo = 0;
        this.tlSpeed = 0;
        this.teleport = false;
        this.wearingVoHinh = false;
        this.isKhongLanh = false;
        this.khangTDHS = false;
        this.isTanHinh = false;
        this.isHoaDa = false;
        this.isLamCham = false;
        this.isDoSPL = false;
        this.isThoBulma = false;
    }

    public void addHp(long hp) {
        if (hp > 0) {
            long potentialHp = (long) this.hp + hp;
            if (potentialHp > this.hpMax) {
                this.hp = this.hpMax;
            } else {
                this.hp = (int) Math.min(potentialHp, 2_147_483_647);
            }
        }
    }

    public void addMp(long mp) {
        long potentialMp = this.mp + mp;

        if (potentialMp > this.mpMax) {
            this.mp = this.mpMax;
        } else if (potentialMp < 0) {
            this.mp = 0;
        } else {
            this.mp = (int) potentialMp;
        }
    }

    public void setHp(long hp) {
        if (hp < 0) {
            this.hp = 0;
        } else {
            this.hp = (int) Math.min(hp, 2_147_483_647);
        }
    }

    public void setMp(long mp) {
        if (mp < 0) {
            this.mp = 0;
        } else {
            this.mp = (int) Math.min(mp, 2_147_483_647);
        }
    }

    private void setIsCrit() {
        if (intrinsic != null && intrinsic.id == 25
                && this.getCurrPercentHP() <= intrinsic.param1) {
            isCrit = true;
        } else if (isCrit100) {
            isCrit100 = false;
            isCrit = true;
        } else {
            isCrit = Util.isTrue(this.crit, ConstRatio.PER100);
        }
    }

    public int getDameAttack(boolean isAttackMob) {
        return getDameAttack(isAttackMob, null);
    }

    public int getDameAttack(boolean isAttackMob, NPoint defender) {
        intrinsic = this.player.playerIntrinsic.intrinsic;
        setIsCrit();
        long dameAttack = this.dame;
        int intrinsicId = intrinsic == null ? 0 : intrinsic.id;
        percentDameIntrinsic = 0;
        int percentDameSkill = 0;
        int percentXDame = 0;
        Skill skillSelect = player.playerSkill.skillSelect;
        if (skillSelect.template.id != Skill.DICH_CHUYEN_TUC_THOI && isCritTele) {
            isCrit = true;
            isCritTele = false;
        }
        switch (skillSelect.template.id) {
            case Skill.DRAGON:
                if (intrinsicId == 1) {
                    percentDameIntrinsic = intrinsic.param1;
                }
                percentDameSkill = skillSelect.getDamage();
                break;
            case Skill.KAMEJOKO:
                if (intrinsicId == 2) {
                    percentDameIntrinsic = intrinsic.param1;
                }
                percentDameSkill = skillSelect.getDamage();
                if (this.player.setClothes.songoku == 5) {
                    percentXDame = 100;
                }
                break;
            case Skill.GALICK:
                if (intrinsicId == 16) {
                    percentDameIntrinsic = intrinsic.param1;
                }
                percentDameSkill = skillSelect.getDamage();
                if (this.player.setClothes.kakarot == 5) {
                    percentXDame = 100;
                }
                break;
            case Skill.ANTOMIC:
                if (intrinsicId == 17) {
                    percentDameIntrinsic = intrinsic.param1;
                }
                percentDameSkill = skillSelect.getDamage();
                break;
            case Skill.TU_SAT:
                percentDameSkill = skillSelect.getDamage();
                if (this.player.setClothes.cadicM == 4) {
                    percentXDame = 20;
                } else if (this.player.setClothes.cadicM == 5) {
                    percentXDame = 50;
                }
                break;
            case Skill.DEMON:
                if (intrinsicId == 8) {
                    percentDameIntrinsic = intrinsic.param1;
                }
                percentDameSkill = skillSelect.getDamage();
                break;
            case Skill.MASENKO:
                if (intrinsicId == 9) {
                    percentDameIntrinsic = intrinsic.param1;
                }
                if (this.player.setClothes.nail == 5) {
                    percentXDame = 80;
                }
                percentDameSkill = skillSelect.getDamage();
                break;

            case Skill.LIEN_HOAN:
                if (intrinsicId == 13) {
                    percentDameIntrinsic = intrinsic.param1;
                }
                percentDameSkill = skillSelect.getDamage();
                if (this.player.setClothes.ocTieu == 5) {
                    percentXDame = 100;
                }
                break;
            case Skill.KAIOKEN:
                percentDameSkill = skillSelect.getDamage();
                if (player.setClothes.thanVuTruKaio == 5) {
                    percentXDame = 100;
                }
                break;
            case Skill.DICH_CHUYEN_TUC_THOI:
                isCrit = true;
                isCritTele = true;
                dameAttack = Util.nextInt((int) (int) Math.min(2_147_483_647L, (dameAttack - (dameAttack / 100 * 5))),
                        (int) (int) Math.min(2_147_483_647L, (dameAttack + (dameAttack / 100 * 5))));
                break;
            case Skill.MAKANKOSAPPO:
                long dameSkill = (long) this.mpMax * skillSelect.getDamage() / 100;
                if (this.player.setClothes.picolo == 5) {
                    dameSkill *= 2;
                }
                return combatStat(dameSkill);
            case Skill.QUA_CAU_KENH_KHI:
                long hpmob = 0;
                long hppl = 0;
                for (Mob mob : this.player.zone.mobs) {
                    if (!mob.isDie()
                            && Util.getDistance(this.player, mob) <= skillSelect.effectRadius(SkillUtil.getRangeQCKK(skillSelect.point))) {
                        hpmob += mob.point.hp;
                    }
                }

                for (Player pl : this.player.zone.getHumanoids()) {
                    if (!pl.isDie() && this.player.id != pl.id
                            && Util.getDistance(this.player, pl) <= skillSelect.effectRadius(SkillUtil.getRangeQCKK(skillSelect.point))) {
                        hppl += pl.nPoint.hp;
                    }
                }

                long dameqckk = hpmob / 10 + hppl / 10 + this.dame * 10L;

                if (this.player.setClothes.kirin == 5) {
                    dameqckk *= 2;
                }

                dameqckk = dameqckk + (Util.nextInt(-5, 5) * dameqckk / 100);
                return combatStat(dameqckk);
            case Skill.DE_TRUNG:
                if (player.setClothes.pikkoroDaimao == 5) {
                    dameAttack = saturatingMultiply(dameAttack, 4);
                }
                return combatStat(dameAttack);
        }

        if (intrinsicId == 18 && this.player.effectSkill.isMonkey) {
            percentDameIntrinsic = intrinsic.param1;
        }

        if (percentDameSkill != 0) {
            dameAttack = percentOf(dameAttack, percentDameSkill);
        }

        dameAttack = addPercent(dameAttack, percentDameIntrinsic);
        dameAttack = addPercent(dameAttack, dameAfter);
        if (this.player.effectSkill != null && this.player.effectSkill.isDameBuff && tlSexyDame
                == 0) {
            int tiLeDame = this.player.effectSkill.tileDameBuff;
            dameAttack = addPercent(dameAttack, tiLeDame);
        }
        if (isAttackMob) {
            for (Integer tl : this.tlDameAttMob) {
                dameAttack = addPercent(dameAttack, tl);
            }
            if (this.player.isPet && ((Pet) this.player).master.charms.tdDeTu > System.currentTimeMillis()) {
                dameAttack = saturatingMultiply(dameAttack, 2);
            }
        }

        dameAfter = 0;

        int resistance = defender == null ? 0 : defender.protection.criticalResistance();
        if (isCrit && resistance > 0 && Util.isTrue(Math.min(100, resistance), 100)) {
            isCrit = false;
        }
        if (isCrit) {
            dameAttack = saturatingMultiply(dameAttack, 2);
            dameAttack = addPercent(dameAttack, tlSDCM);
        }

        dameAttack = addPercent(dameAttack, percentXDame);

        long variation = Math.max(1, dameAttack / 100 * 5);
        dameAttack = saturatingAdd(dameAttack, Util.getOne(-1, 1) * Util.nextLong(variation) + 1);

        if (player.effectSkin != null && player.effectSkin.isXChuong && (player.playerSkill.skillSelect.template.id == Skill.KAMEJOKO || player.playerSkill.skillSelect.template.id == Skill.ANTOMIC || player.playerSkill.skillSelect.template.id == Skill.MASENKO)) {
            dameAttack = saturatingMultiply(dameAttack, xChuong);
            player.effectSkin.isXDame = true;
            player.effectSkin.isXChuong = false;
            player.effectSkin.lastTimeXChuong = System.currentTimeMillis();
        }

        return combatStat(dameAttack);
    }

    public int getCurrPercentHP() {
        if (this.hpMax == 0) {
            return 100;
        }
        return (int) ((long) this.hp * 100 / this.hpMax);
    }

    public int getCurrPercentMP() {
        return this.mpMax > 0 ? (int) ((long) this.mp * 100 / this.mpMax) : 0;
    }

    public void setFullHpMp() {
        this.hp = this.hpMax;
        this.mp = this.mpMax;
    }

    public void subHP(long sub) {
        this.hp -= sub;
        if (this.hp <= 0) {
            this.hp = 0;
            this.setHp(0);
        }
    }

    public void subMP(long sub) {
        this.mp -= sub;
        if (this.mp <= 0) {
            this.mp = 0;
        }

        if (this.mp > 2_147_483_647) {
            this.mp = 2_147_483_647;
        }
    }

    public long calSucManhTiemNang(long tiemNang) {
        if (this.tlTNSM != null) {
            for (Integer bonus : this.tlTNSM) {
                if (bonus != null) {
                    tiemNang = saturatingAdd(tiemNang, percentOf(tiemNang, bonus));
                }
            }
        }
        long tn = tiemNang;
        long now = System.currentTimeMillis();
        if (this.player.charms.tdTriTue > now) {
            tiemNang = saturatingAdd(tiemNang, tn);
        }
        if (this.player.charms.tdTriTue3 > now) {
            tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 3));
        }
        if (this.player.charms.tdTriTue4 > now) {
            tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 8));
        }
        if (this.player.timevip > now) {
            tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 3));
        }
        if (this.player.effectSkill.isChibi && this.player.typeChibi == 2) {
            tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 2));
        }
        if (this.player.getSession() != null && this.player.getSession().vip > 0 || this.player.isPet
                && ((Pet) this.player).master.getSession() != null && ((Pet) this.player).master.getSession().vip > 0) {
            tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 3));
        }
        if (this.player.itemTime != null && this.player.itemTime.isUseDK) {
            tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 2));
        }
        int mapId = player.zone == null ? -1 : player.zone.map.mapId;
        if (MapService.gI().isMapBanDoKhoBau(mapId) && this.player.itemTime != null
                && this.player.itemTime.isUseKhoBauX2) {
            tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 2));
        }
        if (this.player.satellite != null && this.player.satellite.isIntelligent) {
            tiemNang = saturatingAdd(tiemNang, tn / 5);
        }
        if (this.intrinsic != null && this.intrinsic.id == 24) {
            tiemNang = saturatingAdd(tiemNang, percentOf(tiemNang, this.intrinsic.param1));
        }
        if (this.player.isPet) {
            Player master = ((Pet) this.player).master;
            if (master.itemTime.isUseBuaSanta) {
                tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn, 2));
            }
            if (master.nPoint != null && master.nPoint.tlTNSMPet > 0) {
                tiemNang = saturatingAdd(tiemNang, saturatingMultiply(tn / 100, master.nPoint.tlTNSMPet + 100L));
            }
        }
        if (MapService.gI().isMapBanDoKhoBau(mapId)) {
            tiemNang = saturatingAdd(tiemNang, tiemNang / 2);
        }
        if (this.player.cFlag != 0) {
            tiemNang = saturatingAdd(tiemNang, percentOf(tiemNang, this.player.cFlag == 8 ? 10 : 5));
        }
        return Math.max(1L, saturatingMultiply(tiemNang, Manager.RATE_EXP_SERVER));
    }

    private static long saturatingAdd(long value, long bonus) {
        try {
            return Math.addExact(value, bonus);
        } catch (ArithmeticException overflow) {
            return bonus > 0 ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
    }

    private static long saturatingMultiply(long value, long factor) {
        try {
            return Math.multiplyExact(value, factor);
        } catch (ArithmeticException overflow) {
            return (value < 0) == (factor < 0) ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
    }

    private static long percentOf(long value, int percent) {
        return saturatingAdd(saturatingMultiply(value / 100, percent), value % 100 * percent / 100);
    }

    private static long addPercent(long value, int percent) {
        return saturatingAdd(value, percentOf(value, percent));
    }

    private static int combatStat(long value) {
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value));
    }

    public short getTileHutHp(boolean isMob) {
        if (isMob) {
            return (short) (this.tlHutHp + this.tlHutHpMob);
        } else {
            return this.tlHutHp;
        }
    }

    public short getTiLeHutMp() {
        return this.tlHutMp;
    }

    public int subDameInjureWithDeff(long dame) {
        long def = this.def;
        dame -= def;
        if (dame < 0) {
            dame = 1;
        }
        return (int) dame;
    }

    /*------------------------------------------------------------------------*/
    public boolean canOpenPower() {
        return limitPower >= 0 && limitPower < MAX_LIMIT && power >= getPowerLimit();
    }

    public long getPowerLimit() {
        return powerLimitAt(limitPower);
    }

    public long getPowerNextLimit() {
        return powerLimitAt(limitPower + 1);
    }

    public static long powerLimitAt(int tier) {
        return switch (tier) {
            case 0 -> 17_999_999_999L;
            case 1 -> 19_999_999_999L;
            case 2 -> 24_999_999_999L;
            case 3 -> 29_999_999_999L;
            case 4 -> 39_999_999_999L;
            case 5 -> 50_010_000_000L;
            case 6 -> 60_010_000_000L;
            case 7 -> 70_010_000_000L;
            case 8 -> 80_010_000_000L;
            case 9 -> 90_010_000_000L;
            case MAX_LIMIT -> MAX_POWER;
            default -> 0L;
        };
    }

    public int getHpMpLimit() {
        return hpMpLimitAt(limitPower);
    }

    public static int hpMpLimitAt(int tier) {
        switch (tier) {
            case 0:
                return 220000;
            case 1:
                return 240000;
            case 2:
                return 300000;
            case 3:
                return 350000;
            case 4:
                return 400000;
            case 5:
                return 450000;
            case 6:
                return 500000;
            case 7:
                return 525000;
            case 8:
                return 550000;
            case 9:
                return 575000;
            case MAX_LIMIT:
                return 2_000_000;
            default:
                return 0;
        }
    }

    public int getDameLimit() {
        return damageLimitAt(limitPower);
    }

    public static int damageLimitAt(int tier) {
        switch (tier) {
            case 0:
                return 11000;
            case 1:
                return 12000;
            case 2:
                return 15000;
            case 3:
                return 18000;
            case 4:
                return 20000;
            case 5:
                return 22000;
            case 6:
                return 24000;
            case 7:
                return 24500;
            case 8:
                return 25000;
            case 9:
                return 26000;
            case MAX_LIMIT:
                return 100_000;
            default:
                return 0;
        }
    }

    public short getDefLimit() {
        return defenseLimitAt(limitPower);
    }

    public static short defenseLimitAt(int tier) {
        switch (tier) {
            case 0:
                return 550;
            case 1:
                return 600;
            case 2:
                return 700;
            case 3:
                return 800;
            case 4:
                return 1000;
            case 5:
                return 1200;
            case 6:
                return 1400;
            case 7:
                return 1500;
            case 8:
                return 1600;
            case 9:
                return 1800;
            case MAX_LIMIT:
                return 5_000;
            default:
                return 0;
        }
    }

    public byte getCritLimit() {
        return critLimitAt(limitPower);
    }

    public static byte critLimitAt(int tier) {
        switch (tier) {
            case 0:
                return 1;
            case 1:
                return 2;
            case 2:
                return 3;
            case 3:
                return 4;
            case 4:
                return 5;
            case 5:
                return 6;
            case 6:
                return 7;
            case 7:
                return 8;
            case 8:
                return 9;
            case 9:
                return 10;
            case MAX_LIMIT:
                return 15;
            default:
                return 0;
        }
    }

    public long powerUp(long amount) {
        long applied;
        long updatedPower;
        synchronized (this) {
            long limit = player.isPet ? MAX_POWER : getPowerLimit();
            long remaining = Math.max(0L, limit - Math.max(0L, power));
            applied = Math.max(0L, Math.min(amount, remaining));
            power += applied;
            updatedPower = power;
        }
        if (applied > 0) {
            TaskService.gI().checkDoneTaskPower(player, updatedPower);
        }
        return applied;
    }

    public synchronized long tiemNangUp(long amount) {
        long applied = Math.max(0L, Math.min(amount, Long.MAX_VALUE - Math.max(0L, tiemNang)));
        this.tiemNang += applied;
        return applied;
    }

    public void increasePoint(byte type, short point) {
        increasePoint(type, point, player.isPet ? null : player);
    }

    public void increasePoint(byte type, short point, Player recipient) {
        increasePoint(type, point, recipient, 0);
    }

    public boolean increasePoint(byte type, short point, Player recipient, long minimumRemainingPotential) {
        if (point <= 0 || point > 1000 || minimumRemainingPotential < 0) {
            return false;
        }
        synchronized (this) {
            long requested;
            long limit;
            switch (type) {
                case 0 -> {
                    requested = (long) hpg + point * 20;
                    limit = getHpMpLimit();
                }
                case 1 -> {
                    requested = (long) mpg + point * 20;
                    limit = getHpMpLimit();
                }
                case 2 -> {
                    requested = (long) dameg + point;
                    limit = getDameLimit();
                }
                case 3 -> {
                    requested = (long) defg + point;
                    limit = getDefLimit();
                }
                case 4 -> {
                    requested = (long) critg + point;
                    limit = getCritLimit();
                }
                default -> {
                    return false;
                }
            }
            if (requested > limit) {
                sendUpgradeNotice(recipient, "Vui lòng mở giới hạn sức mạnh");
                return false;
            }
            long cost = switch (type) {
                case 0 -> point * (2L * (hpg + 1000L) + point * 20L - 20) / 2;
                case 1 -> point * (2L * (mpg + 1000L) + point * 20L - 20) / 2;
                case 2 -> point * (2L * dameg + point - 1) / 2 * 100;
                case 3 -> point * (2L * (defg + 5L) + point - 1) / 2 * 100_000;
                default -> criticalUpgradeCost(critg, (int) requested);
            };
            if (cost < 0 || tiemNang < cost || tiemNang - cost < minimumRemainingPotential) {
                sendUpgradeNotice(recipient, "Bạn không đủ tiềm năng");
                return false;
            }
            tiemNang -= cost;
            switch (type) {
                case 0 -> hpg = (int) requested;
                case 1 -> mpg = (int) requested;
                case 2 -> dameg = (int) requested;
                case 3 -> defg = (int) requested;
                case 4 -> critg = (int) requested;
            }
        }
        TaskService.gI().checkDoneTaskUseTiemNang(player);
        if (type == 2) {
            TaskService.gI().checkDoneTaskNangCS(player);
        }
        Service.gI().point(player);
        return true;
    }

    private static long criticalUpgradeCost(int firstLevel, int targetLevel) {
        long cost = 0;
        int end = Math.min(targetLevel, CRITICAL_UPGRADE_COSTS.length);
        for (int level = Math.max(0, firstLevel); level < end; level++) {
            cost += CRITICAL_UPGRADE_COSTS[level];
        }
        return cost;
    }

    private static void sendUpgradeNotice(Player recipient, String message) {
        if (recipient != null) {
            Service.gI().sendThongBaoOK(recipient, message);
        }
    }

    public long getFullTN() {
        long tnhp = 0, tnki = 0, tnsd = 0, tng = 0, tncm = 0;

        if (hpg > 0) {
            tnhp = (((hpg / 20L) * (50L + (50L + (hpg / 20L) - 1L)) / 2L) * 20L);
        }
        if (mpg > 0) {
            tnki = (((mpg / 20L) * (50L + (50L + (mpg / 20L) - 1L)) / 2L) * 20L);
        }
        if (dameg > 0) {
            tnsd = ((dameg * (dameg - 1L) * 100L) / 2L);
        }
        if (defg > 0) {
            tng = ((defg * (500000L + (500000L + (defg - 1L) * 100000L))) / 2L);
        }
        if (critg > 0) {
            tncm = criticalUpgradeCost(0, critg);
        }
        return tnhp + tnki + tnsd + tng + tncm;
    }

    //--------------------------------------------------------------------------
    private long lastTimeHoiPhuc;
    private long lastTimeHoiStamina;

    public void update() {
        if (player != null && player.effectSkill != null) {
            if (player.effectSkill.isCharging && player.effectSkill.countCharging < 10) {
                int tiLeHoiPhuc = player.effectSkill.chargeRecoveryPercent;
                if (player.effectSkill.isCharging && !player.isDie() && !player.effectSkill.isHaveEffectSkill()
                        && (hp < hpMax || mp < mpMax)) {
                    long hpRecovered = hpMax / 100 * tiLeHoiPhuc;
                    long mpRecovered = mpMax / 100 * tiLeHoiPhuc;

                    if (hp + hpRecovered > 2_147_483_647) {
                        hpRecovered = 2_147_483_647 - hp;
                    }
                    if (mp + mpRecovered > 2_147_483_647) {
                        mpRecovered = 2_147_483_647 - mp;
                    }

                    PlayerService.gI().hoiPhuc(player, hpRecovered, mpRecovered);

                    if (player.effectSkill.countCharging % 3 == 0) {
                        Service.gI().chat(player, "Phục hồi năng lượng " + getCurrPercentHP() + "%");
                    }
                } else {
                    EffectSkillService.gI().stopCharge(player);
                }
                if (++player.effectSkill.countCharging >= 10) {
                    EffectSkillService.gI().stopCharge(player);
                }
            }

            if (Util.canDoWithTime(lastTimeHoiPhuc, 30000)) {
                PlayerService.gI().hoiPhuc(this.player, hpHoi, mpHoi);
                this.lastTimeHoiPhuc = System.currentTimeMillis();
            }

            if (Util.canDoWithTime(lastTimeHoiStamina, 60000) && this.stamina < this.maxStamina) {
                this.stamina++;
                this.lastTimeHoiStamina = System.currentTimeMillis();

                if (!this.player.isBoss && !this.player.isPet) {
                    PlayerService.gI().sendCurrentStamina(this.player);
                }
            }
        }
    }

    public void dispose() {
        this.intrinsic = null;
        this.player = null;
        this.tlHp = null;
        this.tlMp = null;
        this.tlDef = null;
        this.tlDame = null;
        this.tlDameAttMob = null;
        this.tlTNSM = null;
    }

    public long calPercent(long param, int percent) {
        return param * percent / 100;
    }

}
