package dev.kissoo.mod.modules.impl.hud;

import dev.kissoo.api.utils.render.TextUtil;
import hoprc.api.core.impl.FontManager;
import dev.kissoo.mod.modules.HudElement;
import dev.kissoo.mod.modules.Module;
import dev.kissoo.mod.modules.settings.impl.BooleanSetting;
import dev.kissoo.mod.modules.settings.impl.ColorSetting;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.world.World;

import java.awt.*;

public class CoordsHud extends Module implements HudElement {
    public static CoordsHud INSTANCE;
    private int hudX = 2, hudY = -1;

    private final BooleanSetting shadow = add(new BooleanSetting("Shadow", true));
    private final ColorSetting color = add(new ColorSetting("Color", new Color(208, 0, 0)));

    public CoordsHud() {
        super("Coords", Category.HUD);
        setChinese("坐标显示");
        INSTANCE = this;
    }

    private String getText() {
        if (mc.player == null || mc.world == null) return "XYZ §f0, 0, 0";
        boolean inNether = mc.world.getRegistryKey().equals(World.NETHER);
        int pX = mc.player.getBlockX(), pY = mc.player.getBlockY(), pZ = mc.player.getBlockZ();
        float factor = !inNether ? 0.125F : 8.0F;
        int aX = (int) (mc.player.getX() * factor), aZ = (int) (mc.player.getZ() * factor);
        return "XYZ §f" + pX + ", " + pY + ", " + pZ + " §7[§f" + aX + ", " + aZ + "§7]";
    }

    @Override
    public void onRender2D(DrawContext drawContext, float tickDelta) { renderElement(drawContext, tickDelta); }

    @Override public String getElementName() { return getChinese() != null ? getChinese() : getName(); }
    @Override public int getElementX() { return hudX; }
    @Override public void setElementX(int x) { hudX = x; }

    @Override
    public int getElementY() {
        if (hudY < 0) return mc.getWindow().getScaledHeight() - (int) FontManager.getFontHeight() - 2;
        return hudY;
    }

    @Override public void setElementY(int y) { hudY = y; }
    @Override public int getElementWidth() { return (int) FontManager.getWidth(getText()) + 4; }
    @Override public int getElementHeight() { return (int) FontManager.getFontHeight() + 2; }
    @Override public boolean isElementVisible() { return isOn(); }

    @Override
    public void renderElement(DrawContext context, float tickDelta) {
        TextUtil.drawString(context, getText(), getElementX(), getElementY(), color.getValue().getRGB(), shadow.getValue());
    }
}