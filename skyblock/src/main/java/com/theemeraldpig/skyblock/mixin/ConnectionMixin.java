package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Connection.class)
public class ConnectionMixin implements Guests.Flag {
    @Unique
    private volatile boolean soloskyblock$guest;

    @Override
    public boolean soloskyblock$guest() {
        return soloskyblock$guest;
    }

    @Override
    public void soloskyblock$guest(boolean guest) {
        soloskyblock$guest = guest;
    }
}
