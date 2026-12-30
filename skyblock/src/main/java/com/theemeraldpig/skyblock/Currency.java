package com.theemeraldpig.skyblock;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The two kinds of money. Gems are bought with cash, only come in whole numbers and never turn back into cash. */
public enum Currency {
    CASH, GEMS;

    public double of(PlayerData d) {
        return this == CASH ? d.balance : d.gems;
    }

    public void pay(PlayerData d, double amount) {
        if (this == CASH) d.pay(amount);
        else d.gems += Math.round(amount);
    }

    /** Whole gems, or whole cents. */
    public double round(double amount) {
        return this == CASH ? Math.floor(amount * 100 + 1e-6) / 100 : Math.floor(amount);
    }

    public String text(double amount) {
        return this == CASH ? "§a" + Text.money(amount) : "§d" + Text.number(amount) + (amount == 1 ? " gem" : " gems");
    }

    /** Takes it, or tells the player what they are missing. */
    public boolean charge(ServerPlayer p, double price) {
        if (this == CASH) return Economy.charge(p, price);
        PlayerData d = PlayerData.of(p);
        if (d.gems >= price) {
            d.gems -= Math.round(price);
            return true;
        }
        Text.send(p, "§cYou need " + text(price - d.gems) + "§c more.", "gems");
        Sounds.no(p);
        return false;
    }

    /** Pays one player from another. */
    static void send(ServerPlayer from, ServerPlayer to, Currency c, double amount) {
        amount = c.round(amount);
        if (from == to || !(amount > 0) || !c.charge(from, amount)) return;
        c.pay(PlayerData.of(to), amount);
        Text.send(from, "Sent " + c.text(amount) + "§7 to " + to.getScoreboardName());
        Text.send(to, "Got " + c.text(amount) + "§7 from " + from.getScoreboardName());
        Sounds.coin(to);
    }

    static void buyGems(ServerPlayer p, double gems) {
        gems = Math.floor(gems);
        double price = gems * Config.general.gemPrice;
        if (gems < 1 || !Economy.charge(p, price)) return;
        PlayerData.of(p).gems += Math.round(gems);
        Text.send(p, "Bought " + GEMS.text(gems) + "§7 for §c" + Text.money(price));
        Sounds.coin(p);
    }

    /** Tells somebody something, now or when they next join. */
    static void tell(MinecraftServer server, java.util.UUID id, String text) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        PlayerData d = SkyData.get(server).players.get(id);
        if (p != null) Text.send(p, text);
        else if (d != null && d.mail.size() < 50) d.mail.add(text);
    }
}
