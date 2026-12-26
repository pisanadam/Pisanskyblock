package tr.pisan.uyum;

import net.minecraft.client.gui.components.AbstractCycleButton;
import net.minecraft.client.gui.components.CycleButton;

/** 26.4'te secim dugmesinin dinleyicisi ust sinifa tasindi. */
public interface EskiSecim<V> extends AbstractCycleButton.OnValueChange<V> {
   void onValueChange(CycleButton<V> button, V value);

   @Override
   default void onValueChange(AbstractCycleButton<V> button, V value) {
      this.onValueChange((CycleButton<V>) button, value);
   }
}
