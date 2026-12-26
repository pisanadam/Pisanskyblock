package tr.pisan.uyum;

import java.util.Collection;
import java.util.Optional;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.DeltaTracker;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.sounds.BlockSoundCollection;

/** 26.3 kodunun 26.4'te bulamadiklari (istemci). Cagrilari surumler/arac/Yama.java buraya yonlendirir. */
public final class Uyum {
   private Uyum() {}

   private static SoundEvent hit(BlockSoundCollection<Optional<Holder<SoundEvent>>> sounds) {
      return sounds.hitSound().map(Holder::value).orElseGet(() -> SoundEvents.SHEARS_SNIP.value());
   }

   public static SoundEvent chainHit() { return hit(SoundEvents.CHAIN); }
   public static SoundEvent ironHit() { return hit(SoundEvents.IRON); }
   public static SoundEvent shearsSnip() { return SoundEvents.SHEARS_SNIP.value(); }

   public static void hud(HudElement element, GuiGraphicsExtractor graphics, DeltaTracker delta) {
      element.extractRenderState(graphics);
   }

   public static <T extends Entity> void renderer(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
      Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type), new Kayit<>(provider));
   }

   /** Kayit defteri ayni nesneyi iki kez almaz; mod birkac turu tek nesneyle kaydediyor. */
   private static final class Kayit<T extends Entity> implements EntityRendererProvider<T> {
      private final EntityRendererProvider<T> asil;
      Kayit(EntityRendererProvider<T> asil) { this.asil = asil; }
      @Override public EntityRenderer<T, ?> create(Context context) { return this.asil.create(context); }
   }

   public static <V> CycleButton.Builder<V> values(CycleButton.Builder<V> builder, Collection<V> values) {
      builder.withValues(values);
      return builder;
   }

   public static <V> CycleButton.Builder<V> tooltip(CycleButton.Builder<V> builder, OptionInstance.TooltipSupplier<V> tooltip) {
      builder.withTooltip(tooltip);
      return builder;
   }
}
