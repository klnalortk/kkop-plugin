package com.kkop.service;

import com.kkop.KkopPlugin;
import com.kkop.domain.PlayerIdentity;
import com.kkop.repository.PlayerRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public class IdentityService {
    private final KkopPlugin plugin;
    private final PlayerRepository repo;

    public IdentityService(KkopPlugin plugin) {
        this.plugin = plugin;
        this.repo = plugin.getRepository();
    }

    public PlayerIdentity resolve(UUID uuid) {
        return repo.loadIdentity(uuid);
    }

    public Collection<PlayerIdentity> getAllOnline() {
        List<PlayerIdentity> list = new ArrayList<>();
        for (org.bukkit.entity.Player p : org.bukkit.Bukkit.getOnlinePlayers()) {
            list.add(resolve(p.getUniqueId()));
        }
        return list;
    }
}
