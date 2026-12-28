package insane96mcp.nohunger.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import insane96mcp.insanelib.core.feature.Feature;
import insane96mcp.nohunger.NoHungerFeature;
import net.minecraft.advancements.critereon.MobEffectsPredicate;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashMap;
import java.util.Map;

/**
 * Hunger is converted to Weakness the tick after it's applied, so it would only count for advancements requiring it
 * (e.g. How Did We Get Here?) if it was the last effect obtained. When the conversion is enabled, Weakness counts as Hunger.
 */
@Mixin(targets = "net.minecraft.advancements.critereon.EffectsChangedTrigger$TriggerInstance")
public class EffectsChangedTriggerInstanceMixin {
    @WrapOperation(method = "matches", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/MobEffectsPredicate;matches(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean nohunger$weaknessCountsAsHunger(MobEffectsPredicate predicate, LivingEntity entity, Operation<Boolean> original) {
        if (original.call(predicate, entity))
            return true;
        if (!Feature.isEnabled(NoHungerFeature.class)
                || !NoHungerFeature.convertHungerToWeakness
                || entity.hasEffect(MobEffects.HUNGER))
            return false;
        MobEffectInstance weakness = entity.getEffect(MobEffects.WEAKNESS);
        if (weakness == null)
            return false;
        Map<Holder<MobEffect>, MobEffectInstance> effects = new HashMap<>(entity.getActiveEffectsMap());
        effects.put(MobEffects.HUNGER, weakness);
        return predicate.matches(effects);
    }
}
