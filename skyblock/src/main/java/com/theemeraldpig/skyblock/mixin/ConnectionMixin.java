package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Connection.class)
public class ConnectionMixin implements Guests.Flag {
    @Unique
    private volatile Guests.View soloskyblock$view = Guests.View.MOD;

    @Override
    public Guests.View soloskyblock$view() {
        return soloskyblock$view;
    }

    @Override
    public void soloskyblock$view(Guests.View view) {
        soloskyblock$view = view;
    }
}
