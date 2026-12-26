package tr.pisan.tutus.mixin;

import dev.codex.tacticalarsenal.client.animation.AnimationClip;
import dev.codex.tacticalarsenal.client.animation.ClipPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ClipPlayer.class, remap = false)
public interface ClipAccess {
   @Accessor("clip")
   AnimationClip pisan$clip();

   @Accessor("elapsedSeconds")
   float pisan$elapsed();
}
