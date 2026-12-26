package tr.pisan.uyum;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;

/** 26.2 kodunun 26.1'de bulamadiklari. Cagrilari surumler/arac/Yama.java buraya yonlendirir. */
public final class Uyum {
   private Uyum() {}

   public static Screen screen(Gui gui) {
      return Minecraft.getInstance().screen;
   }
}
