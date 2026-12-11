package nro.models.skill;

import nro.models.player_system.Template.SkillTemplate;

/**
 *
 * @author By Mr Blue
 * 
 */

public class Skill {

    public static final int RANGE_ATTACK_CHIEU_DAM = 100;
    public static final int RANGE_ATTACK_CHIEU_CHUONG = 300;

    public static final byte DEMON = 2;
    public static final byte MASENKO = 3;
    public static final byte TRI_THUONG = 7;
    public static final byte MAKANKOSAPPO = 11;
    public static final byte DE_TRUNG = 12;
    public static final byte LIEN_HOAN = 17;
    public static final byte SOCOLA = 18;

    public static final byte GALICK = 4;
    public static final byte ANTOMIC = 5;
    public static final byte TAI_TAO_NANG_LUONG = 8;
    public static final byte BIEN_KHI = 13;
    public static final byte TU_SAT = 14;
    public static final byte HUYT_SAO = 21;
    public static final byte TROI = 23;

    public static final byte DRAGON = 0;
    public static final byte KAMEJOKO = 1;
    public static final byte THAI_DUONG_HA_SAN = 6;
    public static final byte KAIOKEN = 9;
    public static final byte QUA_CAU_KENH_KHI = 10;
    public static final byte DICH_CHUYEN_TUC_THOI = 20;
    public static final byte THOI_MIEN = 22;

    public static final byte KHIEN_NANG_LUONG = 19;

    public static final byte SUPER_KAME = 24;
    public static final byte LIEN_HOAN_CHUONG = 25;
    public static final byte MA_PHONG_BA = 26;

    public SkillTemplate template;

    public short skillId;

    public int point;

    public long powRequire;

    public int coolDown;

    public long lastTimeUseThisSkill;

    public int dx;

    public int dy;

    public int maxFight;

    public int manaUse;

    public short damage;

    public short currLevel;

    public String moreInfo;

    public short price;
    
    public long lastTimeUseThisSkillbot;

    // Copies keep their own cooldown clock and effects while following the loaded catalog.
    private Skill catalogSkill;
    private volatile Balance balance;

    public record Balance(long powerRequire, int manaUse, int cooldownMs, int dx, int dy, int maxTargets,
                          short damage, boolean customDx, boolean customDy, boolean customTargets,
                          boolean customPowerRequire,
                          Integer effectDurationMs, Integer effectPercent, Integer effectRadius) {
    }

    private Balance configuredBalance() {
        return catalogSkill == null ? balance : catalogSkill.balance;
    }

    public Balance balance() {
        Balance value = configuredBalance();
        return value != null ? value : new Balance(powRequire, manaUse, coolDown, dx, dy, maxFight, damage,
                false, false, false, false, null, null, null);
    }

    public void publishBalance(Balance value) {
        balance = value;
    }

    public short getDamage() {
        Balance value = configuredBalance();
        return value == null ? damage : value.damage();
    }

    public int getCooldown() {
        // Boss definitions and the disciple's second slot have their own native cadence.
        Balance value = configuredBalance();
        return value == null || (catalogSkill != null && coolDown != catalogSkill.coolDown)
                ? coolDown : value.cooldownMs();
    }

    public int getManaUse() {
        Balance value = configuredBalance();
        return value == null ? manaUse : value.manaUse();
    }

    public long getPowerRequire() {
        Balance value = configuredBalance();
        return value == null ? powRequire : value.powerRequire();
    }

    public long getEditedPowerRequire() {
        Balance value = configuredBalance();
        return value != null && value.customPowerRequire() ? value.powerRequire() : 0;
    }

    public int getTargetLimit() {
        Balance value = configuredBalance();
        return value != null && value.customTargets() ? value.maxTargets() : Integer.MAX_VALUE;
    }

    public boolean hasCustomRange() {
        Balance value = configuredBalance();
        return value != null && (value.customDx() || value.customDy());
    }

    public boolean inRange(int distanceX, int distanceY) {
        Balance value = configuredBalance();
        return value == null || (!value.customDx() && !value.customDy())
                || distanceX <= value.dx() && distanceY <= value.dy();
    }

    public int rangeX(int nativeValue) {
        Balance value = configuredBalance();
        return value != null && value.customDx() ? value.dx() : nativeValue;
    }

    public int rangeY(int nativeValue) {
        Balance value = configuredBalance();
        return value != null && value.customDy() ? value.dy() : nativeValue;
    }

    public int effectDuration(int nativeValue) {
        Balance value = configuredBalance();
        return value != null && value.effectDurationMs() != null ? value.effectDurationMs() : nativeValue;
    }

    public int effectPercent(int nativeValue) {
        Balance value = configuredBalance();
        return value != null && value.effectPercent() != null ? value.effectPercent() : nativeValue;
    }

    public int effectRadius(int nativeValue) {
        Balance value = configuredBalance();
        return value != null && value.effectRadius() != null ? value.effectRadius() : nativeValue;
    }

    public Skill() {

    }

    public Skill(Skill skill) {
        this.skillId = skill.skillId;
        this.point = skill.point;
        this.powRequire = skill.powRequire;
        this.coolDown = skill.coolDown;
        this.lastTimeUseThisSkill = skill.lastTimeUseThisSkill;
        this.dx = skill.dx;
        this.dy = skill.dy;
        this.maxFight = skill.maxFight;
        this.manaUse = skill.manaUse;
        this.damage = skill.damage;
        this.moreInfo = skill.moreInfo;
        this.price = skill.price;
        this.template = skill.template;
        this.catalogSkill = skill.catalogSkill != null ? skill.catalogSkill : skill;
    }

    public void dispose() {
        this.template = null;
    }
}
