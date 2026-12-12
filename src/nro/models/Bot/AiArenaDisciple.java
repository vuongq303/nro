package nro.models.Bot;

import nro.models.consts.ConstPlayer;
import nro.models.player.NPoint;
import nro.models.player.Pet;
import nro.models.player.Player;
import nro.models.services.PetService;
import nro.models.skill.Skill;
import nro.models.utils.SkillUtil;

/** Prepares the persistent disciple already owned by an opted-in PvP bot. */
final class AiArenaDisciple {

    private static final int MAX_DISCIPLE_SKILL_LEVEL = 7;

    private AiArenaDisciple() {}

    static boolean prepare(Player owner) {
        Pet disciple = PetService.gI().ensureNormalPet(owner);
        NPoint points = disciple.nPoint;
        int tier = NPoint.MAX_LIMIT;
        boolean statsChanged = points.limitPower != tier || points.power != NPoint.MAX_POWER
                || points.hpg != NPoint.hpMpLimitAt(tier) || points.mpg != NPoint.hpMpLimitAt(tier)
                || points.dameg != NPoint.damageLimitAt(tier) || points.defg != NPoint.defenseLimitAt(tier)
                || points.critg != NPoint.critLimitAt(tier) || points.hp <= 0;
        if (statsChanged) {
            points.limitPower = NPoint.MAX_LIMIT;
            points.power = NPoint.MAX_POWER;
            points.hpg = points.mpg = NPoint.hpMpLimitAt(tier);
            points.dameg = NPoint.damageLimitAt(tier);
            points.defg = NPoint.defenseLimitAt(tier);
            points.critg = NPoint.critLimitAt(tier);
            points.stamina = points.maxStamina;
            points.calPoint();
            points.setFullHpMp();
        }
        boolean restoreFusion = owner.fusion.typeFusion != ConstPlayer.NON_FUSION && disciple.status != Pet.FUSION;
        if (restoreFusion) {
            disciple.status = Pet.FUSION;
        }
        return prepareSkills(disciple) || statsChanged || restoreFusion;
    }

    static boolean fuse(Player owner) {
        if (owner.fusion.typeFusion != ConstPlayer.NON_FUSION || owner.pet == null || owner.pet.isDie()
                || owner.zone == null || owner.isDie()) {
            return false;
        }
        owner.pet.fusion(true);
        return owner.fusion.typeFusion == ConstPlayer.HOP_THE_PORATA;
    }

    private static boolean prepareSkills(Pet disciple) {
        var skills = disciple.playerSkill.skills;
        boolean fifthSkill = disciple.typePet >= 2 && disciple.typePet <= 4;
        int nativeSlots = fifthSkill ? 5 : 4;
        while (skills.size() < nativeSlots) {
            skills.add(SkillUtil.createEmptySkill());
        }
        boolean changed = false;
        for (int slot = 0; slot < nativeSlots; slot++) {
            if (skills.get(slot).skillId == -1) {
                switch (slot) {
                    case 0 -> {
                        int attack = switch (disciple.gender) {
                            case ConstPlayer.NAMEC -> Skill.DEMON;
                            case ConstPlayer.XAYDA -> Skill.GALICK;
                            default -> Skill.DRAGON;
                        };
                        skills.set(0, SkillUtil.createSkill(attack, 1));
                    }
                    case 1 -> disciple.openSkill2();
                    case 2 -> disciple.openSkill3();
                    case 3 -> disciple.openSkill4();
                    case 4 -> disciple.openSkill5();
                    default -> throw new IllegalStateException("Invalid disciple skill slot");
                }
                changed = true;
            }
            Skill current = skills.get(slot);
            if (current == null || current.template == null) {
                skills.set(slot, SkillUtil.createEmptySkill());
                continue;
            }
            var template = SkillUtil.findSkillTemplate(current.template.id);
            if (template == null || template.skillss == null) {
                continue;
            }
            int limit = Math.min(MAX_DISCIPLE_SKILL_LEVEL, Math.min(template.maxPoint, template.skillss.size()));
            if (limit > current.point) {
                Skill upgraded = SkillUtil.createSkill(template.id, limit);
                if (upgraded == null) {
                    continue;
                }
                upgraded.currLevel = current.currLevel;
                upgraded.lastTimeUseThisSkill = current.lastTimeUseThisSkill;
                if (slot == 1) {
                    upgraded.coolDown = 1_000;
                }
                skills.set(slot, upgraded);
                changed = true;
            }
        }
        return changed;
    }
}
