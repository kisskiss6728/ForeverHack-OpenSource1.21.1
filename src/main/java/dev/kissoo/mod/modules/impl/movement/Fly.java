package dev.kissoo.mod.modules.impl.movement;

import hoprc.api.events.eventbus.EventListener;
import dev.kissoo.api.events.impl.KeyboardInputEvent;
import dev.kissoo.api.events.impl.UpdateEvent;
import dev.kissoo.api.utils.math.Timer;
import dev.kissoo.api.utils.player.MovementUtil;
import dev.kissoo.mod.modules.Module;
import dev.kissoo.mod.modules.settings.impl.BooleanSetting;
import dev.kissoo.mod.modules.settings.impl.SliderSetting;
import dev.kissoo.mod.modules.settings.impl.EnumSetting;

import dev.kissoo.api.utils.player.EntityUtil;
import dev.kissoo.api.utils.player.InventoryUtil;
import dev.kissoo.Forever;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.util.Hand;

public class Fly extends Module {
   public static Fly INSTANCE;

   public enum Mode {
      Normal,
      WindJump
   }

   private final EnumSetting<Mode> mode = this.add(new EnumSetting<>("Mode", Mode.Normal));

   private final SliderSetting speedConfig = this.add(new SliderSetting("Speed", 2.5, 0.1, 10.0, () -> this.mode.is(Mode.Normal)));
   private final SliderSetting vspeedConfig = this.add(new SliderSetting("VerticalSpeed", 1.0, 0.1, 5.0, () -> this.mode.is(Mode.Normal)));
   private final BooleanSetting antiKickConfig = this.add(new BooleanSetting("AntiKick", true, () -> this.mode.is(Mode.Normal)).setParent());
   private final BooleanSetting up = this.add(new BooleanSetting("Up", true, () -> this.mode.is(Mode.Normal) && this.antiKickConfig.isOpen()));
   private final BooleanSetting allowSneak = this.add(new BooleanSetting("AllowSneak", false, () -> this.mode.is(Mode.Normal)));

   private final SliderSetting throwDelay = this.add(new SliderSetting("ThrowDelay", 300.0, 0.0, 2000.0, 10.0, () -> this.mode.is(Mode.WindJump)).setSuffix(" ms"));
   private final SliderSetting upJumpSpeed = this.add(new SliderSetting("UpSpeed", 1.2, 0.1, 5.0, 0.1, () -> this.mode.is(Mode.WindJump)));
   private final SliderSetting forwardSpeed = this.add(new SliderSetting("ForwardSpeed", 2.0, 0.0, 10.0, 0.1, () -> this.mode.is(Mode.WindJump)));
   private final SliderSetting maintainTime = this.add(new SliderSetting("MaintainTime", 1000.0, 100.0, 5000.0, 10.0, () -> this.mode.is(Mode.WindJump)).setSuffix(" ms"));

   private final Timer antiKickTimer = new Timer();
   private final Timer antiKick2Timer = new Timer();

   private long boostStartTime = 0L;
   private boolean hasThrown = false;
   private boolean hasJumped = false;

   public Fly() {
      super("Fly", Module.Category.Movement);
      this.setChinese("飞行");
      INSTANCE = this;
   }

   @Override
   public String getInfo() {
      return this.mode.getValue().name();
   }

   @Override
   public void onLogin() {
      this.antiKickTimer.reset();
      this.antiKick2Timer.reset();
   }

   @Override
   public void onEnable() {
      if (nullCheck()) return;

      if (this.mode.is(Mode.Normal)) {
         this.antiKickTimer.reset();
         this.antiKick2Timer.reset();
      } else if (this.mode.is(Mode.WindJump)) {
         this.hasThrown = false;
         this.hasJumped = false;
         this.boostStartTime = 0L;

         if (!throwWindChargeDown()) {
            this.disable();
            return;
         }

         this.hasThrown = true;
         this.boostStartTime = System.currentTimeMillis();
      }
   }

   @Override
   public void onDisable() {
      this.hasThrown = false;
      this.boostStartTime = 0L;
      if (this.mode.is(Mode.WindJump) && mc.player != null) {
         MovementUtil.setMotionX(0);
         MovementUtil.setMotionZ(0);
      }
   }

   @EventListener
   public void onUpdate(UpdateEvent event) {
      if (this.mode.is(Mode.Normal)) {
         handleNormalUpdate();
      } else if (this.mode.is(Mode.WindJump)) {
         handleWindJumpUpdate();
      }
   }

   private void handleNormalUpdate() {
      if (this.antiKickTimer.passed(3900L) && this.antiKickConfig.getValue() && !mc.player.isOnGround()) {
         MovementUtil.setMotionY(-0.04);
         this.antiKickTimer.reset();
      } else if (this.antiKick2Timer.passed(4000L) && this.antiKickConfig.getValue() && !mc.player.isOnGround() && this.up.getValue()) {
         MovementUtil.setMotionY(0.04);
         this.antiKick2Timer.reset();
      } else {
         MovementUtil.setMotionY(0.0);
         if (mc.options.jumpKey.isPressed()) {
            MovementUtil.setMotionY(this.vspeedConfig.getValue());
         } else if (mc.options.sneakKey.isPressed()) {
            MovementUtil.setMotionY(-this.vspeedConfig.getValue());
         }
      }

      double[] move = MovementUtil.directionSpeed(this.speedConfig.getValueFloat());
      MovementUtil.setMotionX(move[0]);
      MovementUtil.setMotionZ(move[1]);
   }

   private void handleWindJumpUpdate() {
      if (mc.player == null || !this.hasThrown || this.boostStartTime == 0L) return;

      long now = System.currentTimeMillis();
      long elapsed = now - this.boostStartTime;
      long waitTime = (long) this.throwDelay.getValue();
      long totalTime = waitTime + (long) this.maintainTime.getValue();

      if (elapsed >= waitTime && elapsed < totalTime) {

         if (!this.hasJumped) {
            if (mc.player.isOnGround()) {
               mc.player.jump();
            }
            MovementUtil.setMotionY(this.upJumpSpeed.getValue());
            this.hasJumped = true;
         }

         double yaw = Math.toRadians(mc.player.getYaw());
         double speed = this.forwardSpeed.getValue();

         MovementUtil.setMotionX(-Math.sin(yaw) * speed);
         MovementUtil.setMotionZ(Math.cos(yaw) * speed);

      }
      else if (elapsed >= totalTime) {
         this.disable();
      }
   }

   @EventListener(priority = -100)
   public void keyboard(KeyboardInputEvent event) {
      if (this.mode.is(Mode.Normal) && !this.allowSneak.getValue()) {
         mc.player.input.sneaking = false;
      }
   }

   private boolean throwWindChargeDown() {
      int windChargeSlot = -1;
      boolean fromInventory = false;

      if (mc.player.getMainHandStack().getItem() == Items.WIND_CHARGE) {
         windChargeSlot = mc.player.getInventory().selectedSlot;
      } else if ((windChargeSlot = InventoryUtil.findItem(Items.WIND_CHARGE)) != -1) {
      } else if ((windChargeSlot = InventoryUtil.findItemInventorySlotFromZero(Items.WIND_CHARGE)) != -1) {
         fromInventory = true;
      }

      if (windChargeSlot == -1) return false;

      float yaw = mc.player.getYaw();
      float pitch = 90.0F;

      Forever.ROTATION.snapAt(yaw, pitch);

      if (mc.player.getMainHandStack().getItem() == Items.WIND_CHARGE) {
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, yaw, pitch));
         mc.player.swingHand(Hand.MAIN_HAND);
      } else if (fromInventory) {
         InventoryUtil.inventorySwap(windChargeSlot, mc.player.getInventory().selectedSlot);
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, yaw, pitch));
         mc.player.swingHand(Hand.MAIN_HAND);
         InventoryUtil.inventorySwap(windChargeSlot, mc.player.getInventory().selectedSlot);
         EntityUtil.syncInventory();
      } else {
         int oldSlot = mc.player.getInventory().selectedSlot;
         InventoryUtil.switchToSlot(windChargeSlot);
         sendSequencedPacket(id -> new PlayerInteractItemC2SPacket(Hand.MAIN_HAND, id, yaw, pitch));
         mc.player.swingHand(Hand.MAIN_HAND);
         InventoryUtil.switchToSlot(oldSlot);
      }

      Forever.ROTATION.snapBack();
      return true;
   }
}