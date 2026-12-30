package com.pisan.bots;

import net.skinsrestorer.api.SkinsRestorerProvider;
import net.skinsrestorer.api.property.SkinIdentifier;
import net.skinsrestorer.api.property.SkinProperty;

import java.util.UUID;

/** SkinsRestorer baglantisi (ayri sinif: eklenti yoksa yuklenmez). */
final class Skins {
    private Skins() { }
    static void set(UUID id, String name, String value, String signature) {
        var sr = SkinsRestorerProvider.get();
        String key = "pisanbot_" + name.toLowerCase(java.util.Locale.ROOT);
        sr.getSkinStorage().setCustomSkinData(key, SkinProperty.of(value, signature));
        sr.getPlayerStorage().setSkinIdOfPlayer(id, SkinIdentifier.ofCustom(key));
    }
}
