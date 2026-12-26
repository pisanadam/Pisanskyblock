package tr.pisan.tutus.mixin;

import dev.codex.tacticalarsenal.client.animation.ClipPlayer;
import dev.codex.tacticalarsenal.client.animation.GunAnimationEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = GunAnimationEngine.class, remap = false)
public interface EngineAccess {
   @Accessor("reloadPlayer")
   ClipPlayer pisan$reload();
}
