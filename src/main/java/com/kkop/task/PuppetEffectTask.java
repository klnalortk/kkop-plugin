package com.kkop.task;

import com.kkop.KkopPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Random;

/**
 * v5.2.1\uff1a\u7b28\u670d\u4e3b\uff08\u88ab\u67b6\u7a7a\u7684\u670d\u4e3b\uff09\u4e13\u5c5e\u7279\u6548\u3002
 *
 * \u6bcf N tick \u5de1\u68c0\u4e00\u6b21\u5728\u7ebf\u73a9\u5bb6\uff1a\u4ec5\u5bf9 OwnerState.PUPPET \u7684\u73a9\u5bb6
 * \u5728\u5176\u5468\u56f4\u751f\u6210\u7d2b\u8272\u6c14\u6ce1\u7c92\u5b50\uff0c\u8ba9\u201c\u88ab\u63a7\u5236\u4f4f\u7684\u7b28\u670d\u4e3b\u201d
 * \u4e00\u773c\u5c31\u80fd\u88ab\u8ba4\u51fa\u6765\u3002
 *
 * \u7c92\u5b50\u7ec4\u5408\uff1a
 *   SPELL_WITCH \u2014\u2014 \u7d2b\u8272\u6c14\u6ce1\uff0c\u5411\u4e0a\u98d8
 *   PORTAL      \u2014\u2014 \u7d2b\u8272\u5149\u70b9\uff0c\u5728\u5934\u9876\u6df7\u4e00\u70b9\u95ea\u70c1
 *
 * \u65e0\u58f0\u97f3\u3001\u65e0\u4f24\u5bb3\u3001\u4e0d\u6539\u53d8\u4efb\u4f55\u6e38\u620f\u72b6\u6001\u3002
 * \u5173\u95ed\u65b9\u5f0f\uff1aconfig.yml -> puppet.effect: false\u3002
 */
public class PuppetEffectTask extends BukkitRunnable {

    private final KkopPlugin plugin;
    private final Random random = new Random();

    public PuppetEffectTask(KkopPlugin plugin) { this.plugin = plugin; }

    @Override
    public void run() {
        if (!plugin.getConfig().getBoolean("puppet.effect", true)) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!plugin.getIdentityService().resolve(p.getUniqueId()).isPuppetOwner()) continue;
            spawnBubbles(p);
        }
    }

    /** \u5728\u73a9\u5bb6\u5468\u56f4\u87ba\u65cb\u5192\u4e00\u5708\u7d2b\u8272\u6c14\u6ce1 */
    private void spawnBubbles(Player p) {
        for (int i = 0; i < 10; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double r = 0.6 + random.nextDouble() * 0.6;
            double y = 0.3 + random.nextDouble() * 1.9;
            double x = Math.cos(angle) * r;
            double z = Math.sin(angle) * r;
            p.spawnParticle(Particle.SPELL_WITCH, x, y, z, 1, 0, 0.12, 0, 0.02);
        }
        // \u5934\u9876\u6df7\u70b9 PORTAL \u7d2b\u5149\uff0c\u6c14\u6ce1\u6548\u679c\u66f4\u660e\u663e
        p.spawnParticle(Particle.PORTAL, 0, 2.1, 0, 3, 0.35, 0.25, 0.35, 0.05);
    }
}
