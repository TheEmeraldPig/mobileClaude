package com.theemeraldpig.skyblock.mixin;

import java.util.Map;
import java.util.concurrent.Executor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What IslandWorlds needs to add a world to a running server. */
@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("levels")
    Map<ResourceKey<Level>, ServerLevel> soloskyblock$levels();

    @Mutable
    @Accessor("levels")
    void soloskyblock$setLevels(Map<ResourceKey<Level>, ServerLevel> levels);

    @Accessor("storageSource")
    LevelStorageSource.LevelStorageAccess soloskyblock$storage();

    @Accessor("executor")
    Executor soloskyblock$executor();
}
