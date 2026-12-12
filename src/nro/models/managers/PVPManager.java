package nro.models.managers;

import nro.models.matches.PVP;
import nro.models.player.Player;
import nro.models.utils.Functions;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PVPManager implements Runnable {

    private static class Holder {
        private static final PVPManager INSTANCE = new PVPManager();
    }

    private final List<PVP> pvps = new CopyOnWriteArrayList<>();
    private volatile boolean isRunning = true;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public static PVPManager gI() {
        return Holder.INSTANCE;
    }

    private PVPManager() {
        executor.submit(this); 
    }

    public void removePVP(PVP pvp) {
        this.pvps.remove(pvp);
    }

    public void addPVP(PVP pvp) {
        this.pvps.add(pvp);
    }

    public PVP getPVP(Player player) {
        for (PVP pvp : this.pvps) {
            if (player != null && (pvp.p1 == player || pvp.p2 == player)) {
                return pvp;
            }
        }
        return null;
    }

    @Override
    public void run() {
        this.update();
    }

    private void update() {
        while (isRunning) {
            try {
                long st = System.currentTimeMillis();
                for (PVP pvp : pvps) {
                    pvp.update();
                }
                Functions.sleep(Math.max(1000 - (System.currentTimeMillis() - st), 10));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void stop() {
        this.isRunning = false;
        executor.shutdownNow();
    }

}
