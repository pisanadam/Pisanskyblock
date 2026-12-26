package tr.pisan.uyum;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Modun iki parametreli HUD cizimleri 26.4'un tek parametreli arayuzune boyle uyar. */
public interface EskiHud extends HudElement {
   void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta);

   @Override
   default void extractRenderState(GuiGraphicsExtractor graphics) {
      this.extractRenderState(graphics, graphics.deltaTracker());
   }
}
