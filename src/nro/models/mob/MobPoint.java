package nro.models.mob;

import nro.models.utils.Util;

public class MobPoint {

    public final Mob mob;
    public volatile int hp;
    public int maxHp;
    public int dame;

    public MobPoint(Mob mob) {
        this.mob = mob;
    }

    public int getHpFull() {
        return maxHp;
    }

    public void setHpFull(int hp) {
        maxHp = hp;
    }

    public int gethp() {
        return hp;
    }

    public void sethp(int hp) {
        this.hp = Math.max(0, hp);
    }

    public int getDameAttack() {
        long damage;
        if (this.dame != 0) {
            int variation = Math.max(0, this.dame / 100);
            damage = (long) this.dame + Util.nextInt(-variation, variation);
        } else {
            int variation = Math.max(0, mob.level * 10);
            int percent = Util.nextInt(mob.pDame - 1, mob.pDame + 1);
            damage = (long) this.getHpFull() * percent / 100 + Util.nextInt(-variation, variation);
        }
        return (int) Math.max(0L, Math.min(damage, Integer.MAX_VALUE));
    }
}
