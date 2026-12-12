package nro.models.boss.doanh_trai;

import nro.models.boss.Boss;
import nro.models.boss.BossData;
import static nro.models.consts.BossType.PHOBANDT;
import nro.models.player.Player;
import nro.models.services.EffectSkillService;

abstract class RedRibbonBoss extends Boss {

    RedRibbonBoss(int id, BossData data) throws Exception {
        super(PHOBANDT, id, data);
    }

    protected final int takeDungeonHit(Player attacker, long damage, boolean piercing) {
        long applied = Math.max(1L, damage / 2 - Math.max(0, this.nPoint.def));
        if (!piercing && this.effectSkill.isShielding) {
            if (applied > this.nPoint.hpMax) {
                EffectSkillService.gI().breakShield(this);
            }
            applied = Math.max(1L, applied / 2);
        }
        int hpLost = (int) Math.min(applied, this.nPoint.hp);
        this.nPoint.subHP(hpLost);
        if (isDie()) {
            this.setDie(attacker);
            die(attacker);
        }
        return hpLost;
    }
}
