package dev.kissoo.mod.modules.impl.misc;

import dev.kissoo.Forever;
import hoprc.api.events.eventbus.EventListener;
import dev.kissoo.api.events.impl.PacketEvent;
import dev.kissoo.api.events.impl.UpdateEvent;
import dev.kissoo.api.utils.math.MathUtil;
import dev.kissoo.api.utils.math.Timer;
import dev.kissoo.api.utils.render.Render3DUtil;
import dev.kissoo.api.utils.render.TextUtil;
import dev.kissoo.api.utils.world.BlockPosX;
import dev.kissoo.core.impl.CommandManager;
import dev.kissoo.mod.modules.Module;
import dev.kissoo.mod.modules.settings.impl.BindSetting;
import dev.kissoo.mod.modules.settings.impl.BooleanSetting;
import dev.kissoo.mod.modules.settings.impl.ColorSetting;
import dev.kissoo.mod.modules.settings.impl.EnumSetting;
import dev.kissoo.mod.modules.settings.impl.SliderSetting;
import dev.kissoo.mod.modules.settings.impl.StringSetting;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class Punctuation extends Module {
   public static Punctuation INSTANCE;

   private static final int  NONCE_LEN  = 8;
   private static final byte MARK_ENEMY = 0x01;

   public enum SendMode {
      Public, Single, Friend
   }

   private final BooleanSetting sound = this.add(new BooleanSetting("Sound", true));
   private final SliderSetting clearTime = this.add(new SliderSetting("ClearTime", 10.0, 0.0, 100.0, 0.1).setSuffix("s"));
   private final ColorSetting color = this.add(new ColorSetting("Color", new Color(255, 255, 255, 100)));
   private final BindSetting enemySpot = this.add(new BindSetting("EnemySpot", -1));
   private final StringSetting key = this.add(new StringSetting("EncryptKey", "IDKWTFTHIS"));

   private final EnumSetting<SendMode> sendMode = this.add(new EnumSetting<>("SendMode", SendMode.Public));
   private final StringSetting singleName = this.add(new StringSetting("SingleName", "TargetPlayer", () -> this.sendMode.getValue() == SendMode.Single));
   private final SliderSetting friendDelay = this.add(new SliderSetting("FriendDelay", 1.0, 0.1, 10.0, 0.1, () -> this.sendMode.getValue() == SendMode.Friend).setSuffix("s"));

   public final ConcurrentHashMap<String, Punctuation.Spot> waypoint = new ConcurrentHashMap<>();

   private final Queue<String> friendQueue = new ConcurrentLinkedQueue<>();
   private String currentPayload = "";
   private final Timer sendTimer = new Timer();

   private boolean pressed = false;

   public Punctuation() {
      super("Punctuation", Module.Category.Misc);
      this.setChinese("标点");
      INSTANCE = this;
   }

   public static SecretKeySpec getKey(String myKey) {
      try {
         byte[] key = myKey.getBytes(StandardCharsets.UTF_8);
         MessageDigest sha = MessageDigest.getInstance("SHA-256");
         key = sha.digest(key);
         key = Arrays.copyOf(key, 16);
         return new SecretKeySpec(key, "AES");
      } catch (Exception var3) {
         return null;
      }
   }

   @Override
   public void onDisable() {
      this.waypoint.clear();
      this.friendQueue.clear();
   }

   @EventListener
   public void onUpdate(UpdateEvent event) {
      this.waypoint.values().removeIf(t -> t.timer.passedS(this.clearTime.getValue()));

      if (this.enemySpot.isPressed() && mc.currentScreen == null) {
         if (!this.pressed) {
            net.minecraft.entity.Entity cam = mc.getCameraEntity();
            if (cam != null && cam.raycast(256.0, 0.0F, false) instanceof BlockHitResult blockHitResult) {
               BlockPos pos = blockHitResult.getBlockPos();
               String payload = this.Encrypt("EnemyHere{" + pos.getX() + "," + pos.getY() + "," + pos.getZ() + "," + this.color.getValue().getRGB() + "}");

               if (payload == null) {
                  CommandManager.sendMessage("§cPunctuation: 加密失败，请检查设置");
               } else {
                  String self = mc.player.getName().getString();
                  this.waypoint.put(self, new Punctuation.Spot(self, pos, this.color.getValue(), new Timer()));
                  if (this.sound.getValue()) {
                     mc.world.playSound(mc.player, mc.player.getBlockPos(), net.minecraft.sound.SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, net.minecraft.sound.SoundCategory.PLAYERS, 100.0F, 1.9F);
                  }
                  CommandManager.sendMessage(self + " marked at §r(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")");

                  switch (this.sendMode.getValue()) {
                     case Public -> mc.player.networkHandler.sendChatMessage(payload);
                     case Single -> {
                        String target = this.singleName.getValue();
                        if (target != null && !target.isEmpty()) {
                           mc.player.networkHandler.sendChatCommand("tell " + target.trim() + " " + payload);
                        }
                     }
                     case Friend -> {
                        if (mc.getNetworkHandler() != null) {
                           this.friendQueue.clear();
                           this.currentPayload = payload;
                           for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
                              String playerName = entry.getProfile().getName();
                              if (!playerName.equals(self) && isFriend(playerName)) {
                                 this.friendQueue.add(playerName);
                              }
                           }
                           this.sendTimer.reset();
                        }
                     }
                  }
               }
            }
         }
         this.pressed = true;
      } else {
         this.pressed = false;
      }

      if (!this.friendQueue.isEmpty() && this.sendMode.getValue() == SendMode.Friend) {
         if (this.sendTimer.passedS(this.friendDelay.getValue())) {
            String targetFriend = this.friendQueue.poll();
            if (targetFriend != null) {
               mc.player.networkHandler.sendChatCommand("tell " + targetFriend + " " + this.currentPayload);
               CommandManager.sendMessage("Mark sent to friend: " + targetFriend);
            }
            this.sendTimer.reset();
         }
      }
   }

   private boolean isFriend(String name) {
      try {
         return Forever.FRIEND.isFriend(name);
      } catch (Exception e) {
         return false;
      }
   }

   @Override
   public void onRender2D(DrawContext context, float tickDelta) {
      for (Punctuation.Spot spot : this.waypoint.values()) {
         Vec3d vector = TextUtil.worldSpaceToScreenSpace(spot.pos().toCenterPos().add(0.0, 1.0, 0.0));
         String text = "§a" + spot.name() + " §f(" + spot.pos().getX() + ", " + spot.pos().getY() + ", " + spot.pos().getZ() + ")";
         if (vector.z > 0.0 && vector.z < 1.0) {
            double posX = vector.x;
            double posY = vector.y;
            double endPosX = Math.max(vector.x, vector.z);
            float diff = (float) (endPosX - posX) / 2.0F;
            float textWidth = mc.textRenderer.getWidth(text);
            float tagX = (float) ((posX + diff - textWidth / 4.0F) * 1.0);
            context.getMatrices().push();
            context.getMatrices().scale(0.5F, 0.5F, 1.0F);
            context.drawText(mc.textRenderer, text, (int) tagX * 2, (int) (posY - 11.0 + 9.0 * 1.2) * 2, -1, true);
            context.getMatrices().pop();
         }
      }
   }

   @Override
   public void onRender3D(MatrixStack matrixStack) {
      for (Punctuation.Spot spot : this.waypoint.values()) {
         Render3DUtil.drawFill(
                 matrixStack,
                 new Box(spot.pos().getX() + 0.25, -60.0, spot.pos().getZ() + 0.25, spot.pos().getX() + 0.75, 320.0, spot.pos().getZ() + 0.75),
                 spot.color()
         );
      }
   }

   @EventListener
   private void PacketReceive(PacketEvent.Receive event) {
      if (!nullCheck()) {
         if (event.getPacket() instanceof GameMessageS2CPacket packet && packet.content() != null) {
            mc.execute(() -> this.receive(packet.content().getString()));
         }
         if (event.getPacket() instanceof ChatMessageS2CPacket packet) {
            if (packet.unsignedContent() != null) {
               mc.execute(() -> this.receive(packet.unsignedContent().getString()));
            } else {
               mc.execute(() -> this.receive(packet.body().content()));
            }
         }
      }
   }

   public boolean receive(String s) {
      try {
         if (s == null) return false;
         String cleanStr = s.replaceAll("§[a-zA-Z0-9]", "");

         String[] words = cleanStr.split(" ");
         String decrypt = null;
         for (String word : words) {
            word = word.replaceAll("[^a-zA-Z0-9+/=]", "");
            if (word.length() < 10) continue;

            String tempDecrypt = this.Decrypt(word);
            if (tempDecrypt != null && tempDecrypt.contains("EnemyHere")) {
               decrypt = tempDecrypt;
               break;
            }
         }

         if (decrypt == null) return false;

         Pattern pattern = Pattern.compile("\\{(.*?)}");
         Matcher matcher = pattern.matcher(decrypt);
         if (matcher.find()) {
            String pos = matcher.group(1);
            String[] posSplit = pos.split(",");
            if (posSplit.length == 3 || posSplit.length == 4) {
               if (this.sound.getValue()) {
                  mc.world.playSound(mc.player, mc.player.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 100.0F, 1.9F);
               }

               double x = Double.parseDouble(posSplit[0]);
               double y = Double.parseDouble(posSplit[1]);
               double z = Double.parseDouble(posSplit[2]);
               Color c = posSplit.length == 4 ? new Color((int) Double.parseDouble(posSplit[3]), true) : this.color.getValue();

               pattern = Pattern.compile("<(.*?)>");
               matcher = pattern.matcher(s);
               String sender = matcher.find() ? matcher.group(1) : cleanStr.split(" ")[0].replaceAll("[^a-zA-Z0-9_]", "");
               String keyName = sender.isEmpty() ? MathUtil.random(0.0F, 1.0E9F) + "" : sender;

               this.waypoint.put(keyName, new Punctuation.Spot(sender, new BlockPosX(x, y, z), c, new Timer()));
               CommandManager.sendMessage(sender + " marked at §r(" + posSplit[0] + ", " + posSplit[1] + ", " + posSplit[2] + ")");
               return true;
            }
         }
      } catch (Exception var20) {
         var20.printStackTrace();
      }
      return false;
   }

   private static byte[] xorStream(byte[] data, String userKey, String salt) {
      try {
         MessageDigest md = MessageDigest.getInstance("SHA-256");
         md.update(userKey.getBytes(StandardCharsets.UTF_8));
         md.update(salt.getBytes(StandardCharsets.UTF_8));
         byte[] block = md.digest();
         byte[] out = new byte[data.length];
         for (int i = 0; i < data.length; i++) {
            if (i > 0 && i % 32 == 0) {
               md.reset(); md.update(block); md.update((byte)(i / 32));
               block = md.digest();
            }
            out[i] = (byte)(data[i] ^ block[i % 32]);
         }
         return out;
      } catch (Exception e) { return data.clone(); }
   }

   public String Encrypt(String strToEncrypt) {
      try {
         Matcher m = Pattern.compile("EnemyHere\\{(-?\\d+),(-?\\d+),(-?\\d+),(-?\\d+)\\}")
                 .matcher(strToEncrypt);
         if (!m.find()) return null;

         int x   = Integer.parseInt(m.group(1));
         int y   = Integer.parseInt(m.group(2));
         int z   = Integer.parseInt(m.group(3));
         int col = Integer.parseInt(m.group(4));

         byte[] payload = new byte[15];
         payload[0] = MARK_ENEMY;
         putInt(payload, 1, x);
         putShort(payload, 5, (short) y);
         putInt(payload, 7, z);
         putInt(payload, 11, col);

         byte[] nonce = new byte[NONCE_LEN];
         new SecureRandom().nextBytes(nonce);
         byte[] enc  = xorStream(payload, this.key.getValue(), toHex(nonce));

         byte[] wire = new byte[NONCE_LEN + enc.length];
         System.arraycopy(nonce, 0, wire, 0,         NONCE_LEN);
         System.arraycopy(enc,   0, wire, NONCE_LEN, enc.length);
         return Base64.getEncoder().encodeToString(wire);
      } catch (Exception e) { return null; }
   }

   public String Decrypt(String strToDecrypt) {
      try {
         byte[] wire = Base64.getDecoder().decode(strToDecrypt);
         if (wire.length != NONCE_LEN + 15) return null;

         byte[] nonce   = Arrays.copyOf(wire, NONCE_LEN);
         byte[] payload = xorStream(Arrays.copyOfRange(wire, NONCE_LEN, wire.length),
                                    this.key.getValue(), toHex(nonce));

         if (payload[0] != MARK_ENEMY) return null;

         int   x   = getInt(payload, 1);
         short y   = getShort(payload, 5);
         int   z   = getInt(payload, 7);
         int   col = getInt(payload, 11);

         return "EnemyHere{" + x + "," + y + "," + z + "," + col + "}";
      } catch (Exception e) { return null; }
   }

   private static void putInt(byte[] b, int off, int v) {
      b[off]   = (byte)(v >> 24); b[off+1] = (byte)(v >> 16);
      b[off+2] = (byte)(v >>  8); b[off+3] = (byte) v;
   }
   private static void putShort(byte[] b, int off, short v) {
      b[off] = (byte)(v >> 8); b[off+1] = (byte) v;
   }
   private static int getInt(byte[] b, int off) {
      return ((b[off]&0xFF)<<24)|((b[off+1]&0xFF)<<16)|((b[off+2]&0xFF)<<8)|(b[off+3]&0xFF);
   }
   private static short getShort(byte[] b, int off) {
      return (short)(((b[off]&0xFF)<<8)|(b[off+1]&0xFF));
   }
   private static String toHex(byte[] b) {
      StringBuilder sb = new StringBuilder(b.length * 2);
      for (byte v : b) sb.append(String.format("%02x", v));
      return sb.toString();
   }

   public record Spot(String name, BlockPos pos, Color color, Timer timer) {
   }
}