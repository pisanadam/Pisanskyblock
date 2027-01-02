package me.gypopo.economyshopgui.providers.priceModifiers;

import org.bukkit.entity.Player;

/**
 * Yalniz DERLEME icin bos kopya: gercegi EconomyShopGUI jar'inda. PisanCore jar'ina GIRMEMELI
 * (pom.xml'de maven-jar-plugin ile dislanir), yoksa iki ayri sinif olur ve fiyat carpani baglanmaz.
 */
public class PriceModifier {
    public double modify(Player player, double price) { return price; }
}
