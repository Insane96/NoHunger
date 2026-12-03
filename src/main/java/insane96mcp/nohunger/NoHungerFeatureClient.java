package insane96mcp.nohunger;

import insane96mcp.insanelib.InsaneLib;
import insane96mcp.insanelib.core.feature.Feature;
import insane96mcp.insanelib.core.feature.LoadFeature;
import insane96mcp.insanelib.core.feature.config.Config;
import insane96mcp.insanelib.mixin.accessor.GuiGraphicsAccessor;
import insane96mcp.insanelib.util.MCUtils;
import insane96mcp.nohunger.event.NHEventFactory;
import insane96mcp.nohunger.mixin.client.GuiAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@LoadFeature(module = NoHunger.CLIENT_MODULE, name = "No Hunger", canBeDisabled = false)
@EventBusSubscriber(modid = NoHunger.MOD_ID, value = Dist.CLIENT)
public class NoHungerFeatureClient extends Feature {
    private static final Identifier ARMOR_EMPTY_SPRITE = Identifier.withDefaultNamespace("hud/armor_empty");
    private static final Identifier ARMOR_HALF_SPRITE = Identifier.withDefaultNamespace("hud/armor_half");
    private static final Identifier ARMOR_FULL_SPRITE = Identifier.withDefaultNamespace("hud/armor_full");
    private static final String HEALTH_LANG = NoHunger.lang("tooltip.health");
    private static final String MISSING_HEALTH_LANG = NoHunger.lang("tooltip.missing_health");
    private static final String SEC_LANG = NoHunger.lang("tooltip.sec");
    private static final String OVER_LANG = NoHunger.lang("tooltip.over");

    @Config(description = "If enabled, Foods will show \"Snack\" or \"Nosh\" when the food instantly heals and \"Meal\" or \"Feast\" when the food heals over time. If advanced tooltips are enabled, the food will show how much it restores")
    public static Boolean foodTooltip$enabled = true;
    @Config(description = "Always show exact values in the food tooltip instead of \"Snack\", \"Feast\", etc.")
    public static Boolean foodTooltip$alwaysAdvancedTooltip = true;
    @Config(description = "Above how much health restored food tooltip will show Nosh instead of Snack")
    public static Double foodTooltip$noshThreshold = 1d;
    @Config(description = "Above how much health restored food tooltip will show Feast instead of Meal")
    public static Double foodTooltip$feastThreshold = 7d;

    @Config(description = "Armor is rendered in the place of Hunger bar")
    public static Boolean renderArmorAtHunger = true;

    @Config(description = "If true, the overtime regen overlay will always render on the first row of hearts, capping at 20 health. Useful for mods that change heart rendering, showing them on the same row")
    public static Boolean otRegenOverlay$forceFirstRow = false;

    @Override
    public void registerEvents() {
        // Event handlers are static and registered by @EventBusSubscriber, which also handles the mod bus ones
    }

    @SubscribeEvent
    public static void registerArmorLayer(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.AIR_LEVEL, NoHunger.id("armor"), (guiGraphics, partialTick) -> {
            Minecraft mc = Minecraft.getInstance();
            if (Feature.isEnabled(NoHungerFeature.class) && renderArmorAtHunger && mc.gameMode != null && mc.gameMode.canHurtPlayer() && !mc.options.hideGui)
                renderArmor(guiGraphics, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        });
    }

    protected static void renderArmor(GuiGraphicsExtractor guiGraphics, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
            return;
        Gui gui = mc.gui;
        Profiler.get().push(NoHunger.MOD_ID + ":armor");

        int left = width / 2 + 82;
        int top = height - gui.rightHeight;

        int level = mc.player.getArmorValue();
        for (int i = 1; level > 0 && i < 20; i += 2)
        {
            if (i < level)
                guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_FULL_SPRITE, left, top, 9, 9);
            else if (i == level)
                blitSpriteVerticallyMirrored(guiGraphics, ARMOR_HALF_SPRITE, left, top, 9, 9);
            else
                guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, ARMOR_EMPTY_SPRITE, left, top, 9, 9);
            left -= 8;
        }
        if (level > 0)
            gui.rightHeight += 10;

        Profiler.get().pop();
    }

    protected static void blitSpriteVerticallyMirrored(GuiGraphicsExtractor guiGraphics, Identifier sprite, int x, int y, int width, int height) {
        TextureAtlasSprite textureAtlasSprite = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.GUI).getSprite(sprite);
        ((GuiGraphicsAccessor) guiGraphics).invokeInnerBlit(
                RenderPipelines.GUI_TEXTURED,
                textureAtlasSprite.atlasLocation(),
                x, x + width, y, y + height,
                textureAtlasSprite.getU1(), textureAtlasSprite.getU0(),
                textureAtlasSprite.getV0(), textureAtlasSprite.getV1(),
                -1);
    }

    protected static final Identifier OT_REGEN_LOCATION = NoHunger.id("textures/gui/ot_regen.png");
    protected static final int OT_REGEN_COLOR = ARGB.colorFromFloat(1f, 0.9f, 0.9f, 0.9f);

    // LOWEST: registerAbove(PLAYER_HEALTH, ...) always inserts immediately after PLAYER_HEALTH, so whichever mod
    // calls it last claims that adjacent slot and pushes earlier registrants (e.g. Insane Survival Overhaul's
    // regenerating absorption bar, which also anchors to PLAYER_HEALTH) further out. Registering last here means
    // this layer renders right after PLAYER_HEALTH, before any other mod's leftHeight-inflating layer can run.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void registerGui(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.PLAYER_HEALTH, NoHunger.id("ot_regen"), (guiGraphics, partialTick) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!Feature.isEnabled(NoHungerFeature.class)
                    || mc.gameMode == null
                    || !mc.gameMode.canHurtPlayer()
                    || mc.options.hideGui)
                return;

            Player player = mc.player;
            if (player == null)
                return;

            float regenLeft = NoHungerFeature.getFoodRegenLeft(player);
            if (regenLeft <= 0)
                return;

            float regenStrength = NoHungerFeature.getFoodRegenStrength(player) * 20;
            if (regenStrength == 0f)
                return;

            Gui gui = mc.gui;
            GuiAccessor accessor = (GuiAccessor) gui;
            RandomSource random = accessor.getRandom();

            float currentHealth = player.getHealth();
            int ceilCurrentHealth = Mth.ceil(currentHealth);
            int displayHealth = accessor.getDisplayHealth();
            float maxHealth = player.getMaxHealth();
            float f = Math.max(maxHealth, Math.max(displayHealth, ceilCurrentHealth));
            int absorptionAmount = Mth.ceil(player.getAbsorptionAmount());
            boolean forceFirstRow = otRegenOverlay$forceFirstRow;
            int rows = forceFirstRow ? 1 : Mth.ceil((f + absorptionAmount) / 2f / 10f);
            int rowHeight = Math.max(10 - (rows - 2), 3);

            int guiWidth = mc.getWindow().getGuiScaledWidth();
            int guiHeight = mc.getWindow().getGuiScaledHeight();
            int x = guiWidth / 2 - 91;
            int y = guiHeight - gui.leftHeight + (rows - 1) * rowHeight + 10;

            int i = Mth.ceil(f / 2f);
            int j = Mth.ceil(absorptionAmount / 2f);
            if (forceFirstRow) {
                i = Math.min(i, 10);
                j = 0;
            }
            int totalPixels = Math.min(i * 8, Mth.ceil(regenLeft / 2f * 8f));
            int tickCount = gui.getGuiTicks();
            // Same seed as vanilla Gui#extractPlayerHealth (int multiplication, overflow included) so the low health shake matches the hearts
            random.setSeed(tickCount * 312871);
            int offsetHeartIndex = player.hasEffect(MobEffects.REGENERATION) ? tickCount % Mth.ceil(f + 5f) : -1;

            if (!FMLLoader.getCurrent().isProduction())
                player.sendOverlayMessage(Component.literal("Health: " + currentHealth + " totalPixels: " + totalPixels + " regenLeft: " + regenLeft + " regenStrength: " + regenStrength));

            for (int l = i + j - 1; l >= 0; l--) {
                int i1 = l / 10;
                int j1 = l % 10;
                int k1 = x + j1 * 8;
                int l1 = y - i1 * rowHeight;
                if (ceilCurrentHealth + absorptionAmount <= 4)
                    l1 += random.nextInt(2);
                if (l < i && l == offsetHeartIndex)
                    l1 -= 2;

                if (l < i) {
                    int coveredPixels = Mth.clamp(totalPixels - l * 8, 0, 9);
                    if (coveredPixels > 0)
                        guiGraphics.blit(RenderPipelines.GUI_TEXTURED, OT_REGEN_LOCATION, k1, l1, 0, 0, coveredPixels, 9, 9, 9, OT_REGEN_COLOR);
                }
            }
        });
    }

    //Render before Regenerating absorption
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void removeFoodBar(final RenderGuiLayerEvent.Pre event) {
        if (!Feature.isEnabled(NoHungerFeature.class))
            return;

        if (event.getName().equals(VanillaGuiLayers.FOOD_LEVEL))
            event.setCanceled(true);
        //Remove armor bar to render it on the right
        if (event.getName().equals(VanillaGuiLayers.ARMOR_LEVEL) && renderArmorAtHunger)
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
		if (!Feature.isEnabled(NoHungerFeature.class)
				|| !event.getItemStack().has(DataComponents.FOOD)
				// Fish buckets have food (for feeding nautiluses) but players can't eat them
				|| !event.getItemStack().has(DataComponents.CONSUMABLE)
                || !foodTooltip$enabled)
			return;
		Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null)
            return;

        ItemStack stack = event.getItemStack();
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food == null)
            return;
        Consumable consumable = stack.get(DataComponents.CONSUMABLE);

        //ChatFormatting color = FoodDrinks.isRawFood(event.getItemStack().getItem()) ? ChatFormatting.DARK_RED : ChatFormatting.GRAY;
        ChatFormatting color = ChatFormatting.GREEN;
        MutableComponent component = null;
        if (NoHungerFeature.healsOverTime(food, false)) {
            float healHp = NHEventFactory.getApplyOverTimeHealAmount(stack, MCUtils.computeFoodFormula(food, consumable, NoHungerFeature.foodHeal$overTime), null);
            // HP per second
            float strength = MCUtils.computeFoodFormula(food, consumable, NoHungerFeature.foodHeal$overTimeStrength) * NoHungerFeature.getRegenSpeedMultiplier(player);
            if (healHp <= 0f || strength <= 0f)
                return;
            float heal = healHp / 2f;
            if (mc.options.advancedItemTooltips || foodTooltip$alwaysAdvancedTooltip) {
                component = Component.literal(InsaneLib.ONE_DECIMAL_FORMATTER.format(heal))
                        .append(Component.translatable(HEALTH_LANG))
                        .append(CommonComponents.space())
                        .append(Component.translatable(OVER_LANG))
                        .append(CommonComponents.space())
                        .append(InsaneLib.ONE_DECIMAL_FORMATTER.format(healHp / strength))
                        .append(Component.translatable(SEC_LANG));
            }
            else {
                component = Component.translatable("nohunger.tooltip.meal");
                if (heal > foodTooltip$feastThreshold)
                    component = Component.translatable("nohunger.tooltip.feast");
            }
        }
        else if (NoHungerFeature.doesHealInstantly()) {
            float healHp = NHEventFactory.getInstantHealAmount(stack, NoHungerFeature.getInstantHealAmount(food, consumable, false), null);
            if (healHp <= 0f)
                return;
            float heal = healHp / 2f;
            if (mc.options.advancedItemTooltips || foodTooltip$alwaysAdvancedTooltip) {
                component = Component.literal(InsaneLib.ONE_DECIMAL_FORMATTER.format(heal))
                        .append(Component.translatable(HEALTH_LANG));
            }
            else if (heal >= foodTooltip$noshThreshold)
                component = Component.translatable("nohunger.tooltip.nosh");
            else
                component = Component.translatable("nohunger.tooltip.snack");
        }
        if (component != null)
            event.getToolTip().add(component.withStyle(color));
    }
}
