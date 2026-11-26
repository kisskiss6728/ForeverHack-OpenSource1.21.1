package dev.kissoo.mod.modules.impl.combat;

import dev.kissoo.Forever;
import dev.kissoo.api.events.impl.ClientTickEvent;
import dev.kissoo.api.events.impl.RotationEvent;
import dev.kissoo.api.utils.math.Timer;
import dev.kissoo.mod.modules.Module;
import dev.kissoo.mod.modules.settings.impl.BooleanSetting;
import dev.kissoo.mod.modules.settings.impl.SliderSetting;
import hoprc.api.events.eventbus.EventListener;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

public class AntiHCQ extends Module {

    private final SliderSetting range = this.add(
            new SliderSetting("Range", 4.0, 0.0, 6.0, 0.1).setSuffix("m")
    );
    private final SliderSetting delay = this.add(
            new SliderSetting("Delay", 100, 0, 1000).setSuffix("ms")
    );
    private final BooleanSetting rotation = this.add(
            new BooleanSetting("Rotation", true)
    );
    private final BooleanSetting onlyHole = this.add(
            new BooleanSetting("Only Hole", true)
    );

    private final Timer breakTimer = new Timer();
    private final Timer rotationTimer = new Timer();
    private Vec3d rotationTarget = null;

    public AntiHCQ() {
        super("AntiHCQ", Category.Combat);
        this.setChinese("反邓伟业");
    }

    @Override
    public void onEnable() {
        rotationTarget = null;
        breakTimer.reset();
        rotationTimer.reset();
    }

    @Override
    public void onDisable() {
        rotationTarget = null;
    }

    @EventListener
    public void onTick(ClientTickEvent event) {
        if (nullCheck()) return;

        if (onlyHole.getValue() && !Forever.HOLE.isHole(mc.player.getBlockPos())) {
            return;
        }

        if (!breakTimer.passedMs(delay.getValue())) return;

        EndCrystalEntity targetCrystal = null;
        double minDist = Double.MAX_VALUE;

        for (Entity entity : Forever.THREAD.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal)) continue;
            if (!crystal.isAlive()) continue;

            double dist = mc.player.distanceTo(crystal);
            
            if (dist > range.getValue()) continue;
            
            if (!mc.player.canSee(crystal)) continue;

            if (dist < minDist) {
                minDist = dist;
                targetCrystal = crystal;
            }
        }

        if (targetCrystal != null) {
            if (rotation.getValue()) {
                rotationTarget = targetCrystal.getPos();
                rotationTimer.reset();
            }

            mc.getNetworkHandler().sendPacket(
                    PlayerInteractEntityC2SPacket.attack(targetCrystal, mc.player.isSneaking())
            );
            mc.player.swingHand(Hand.MAIN_HAND);
            mc.player.resetLastAttackedTicks();
            
            breakTimer.reset();
        }
    }

    @EventListener
    public void onRotate(RotationEvent event) {
        if (rotationTimer.passedMs(300)) {
            rotationTarget = null;
        }
        
        if (rotationTarget != null && rotation.getValue()) {
            event.setTarget(rotationTarget, 1.0F, 100.0F);
        }
    }
}