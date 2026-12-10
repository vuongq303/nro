package nro.models.boss;

import java.util.Arrays;
import nro.models.consts.BossStatus;
import nro.models.consts.ConstPlayer;
import nro.models.player.Player;
import nro.models.skill.Skill;
import nro.models.utils.SkillUtil;

final class AdminStandaloneBoss extends Boss {

    private static final long EMPTY_ZONE_LIMIT_MILLIS = 15 * 60 * 1000L;
    private long lastPlayerSeen = System.currentTimeMillis();

    AdminStandaloneBoss(int id, BossData source, String spawnName, int mapId) throws Exception {
        super(id, true, false, standaloneData(source, spawnName, mapId));
    }

    private static BossData standaloneData(BossData source, String spawnName, int mapId) {
        return new BossData(spawnName == null ? source.getName().strip() : spawnName,
                source.getGender(), source.getOutfit(), source.getDame(), source.getHp(), new int[]{mapId},
                source.getSkillTemp(), ownLines(source.getTextS()), ownLines(source.getTextM()),
                ownLines(source.getTextE()), 0);
    }

    private static String[] ownLines(String[] lines) {
        // Contextual speakers can be absent in a manually selected zone.
        return lines == null ? new String[0] : Arrays.stream(lines)
                .filter(line -> line != null && line.startsWith("|-1|"))
                .toArray(String[]::new);
    }

    @Override
    protected void initSkill() {
        for (int[] spec : this.data[this.currentLevel].getSkillTemp()) {
            Skill skill = SkillUtil.createSkill(spec[0], spec[1]);
            if (skill == null) continue;
            if (spec.length >= 3) skill.coolDown = spec[2];
            this.playerSkill.skills.add(skill);
        }
        if (this.playerSkill.skills.isEmpty()) {
            int basicSkill = switch (this.gender) {
                case ConstPlayer.NAMEC -> Skill.DEMON;
                case ConstPlayer.XAYDA -> Skill.GALICK;
                default -> Skill.DRAGON;
            };
            Skill skill = SkillUtil.createSkill(basicSkill, 1);
            if (skill != null) this.playerSkill.skills.add(skill);
        }
    }

    @Override
    public void attack() {
        if (!this.playerSkill.skills.isEmpty()) super.attack();
    }

    @Override
    public void autoLeaveMap() {
        long now = System.currentTimeMillis();
        if (this.zone.getNumOfPlayers() > 0) {
            this.lastPlayerSeen = now;
        } else if (now - this.lastPlayerSeen >= EMPTY_ZONE_LIMIT_MILLIS) {
            this.changeStatus(BossStatus.LEAVE_MAP);
        }
    }

    @Override
    public void die(Player killer) {
        // This encounter does not dispatch events, tasks, loot, or dungeon progress.
        this.changeStatus(BossStatus.DIE);
    }
}
