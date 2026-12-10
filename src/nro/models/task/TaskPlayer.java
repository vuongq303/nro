package nro.models.task;

import nro.models.network.MySession;

/**
 *
 * @author By Mr Blue
 * 
 */

public class TaskPlayer {

    public TaskMain taskMain;

    public SideTask sideTask;

    public ClanTask clanTask;

    public Progress lastSentProgress;

    public record Progress(MySession session, int taskId, int step, short count) {
        public boolean matches(MySession session, int taskId, int step, short count) {
            return this.session == session && this.taskId == taskId && this.step == step && this.count == count;
        }
    }

    public TaskPlayer() {
        this.sideTask = new SideTask();
        this.clanTask = new ClanTask();
    }

    public synchronized void dispose() {
        this.taskMain = null;
        this.sideTask = null;
        this.clanTask = null;
        this.lastSentProgress = null;
    }

}
