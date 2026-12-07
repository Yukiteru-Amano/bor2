package net.donila.friend.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import java.util.List;
import net.donila.friend.McFriend;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.face.Aim;
import net.donila.friend.face.Clip;
import net.donila.friend.face.Eyes;
import net.donila.friend.face.Face;
import net.donila.friend.face.Faced;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

@Environment(EnvType.CLIENT)
public class FaceLayer<S extends FacedState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
   private static final Identifier EYES = McFriend.id("textures/entity/peeper_eyes.png");
   private static final Identifier VEIN = McFriend.id("textures/entity/vein.png");
   private static final float ВЕНА_X = 2.4F;
   private static final float ВЕНА_Y = -6.4F;
   private static final float ВЕНА_РАЗМЕР = 1.6F;
   private static final double CANVAS_W = 900.0;
   private static final double CANVAS_H = 420.0;
   private static final float FACE_Z = -4.0F;
   private static final float FACE_MID_Y = -4.0F;
   private static final float PUPIL_AHEAD = 0.1F;
   private static final float ШОВ = 0.5F;
   private static final float SHEET = 256.0F;
   private static final float WHITE_U = 0.0F;
   private static final float WHITE_V = 0.0F;
   private static final float WHITE_W = 176.0F;
   private static final float WHITE_H = 252.0F;
   private static final float PUPIL_U = 176.0F;
   private static final float PUPIL_V = 0.0F;
   private static final float PUPIL_W = 80.0F;
   private static final float PUPIL_H = 80.0F;
   private static final float GLINT_U = 176.0F;
   private static final float GLINT_V = 80.0F;
   private static final float GLINT_W = 40.0F;
   private static final float GLINT_H = 40.0F;
   private static final float БЛИК_ВПЕРЁД = 0.05F;
   private static volatile boolean lasers;
   private static final float LASER = 640.0F;
   private static final double НАПЛЫВ = 40.0;
   private static final double СЖАТИЕ = 0.05;

   public static void lasers(boolean on) {
      lasers = on;
   }

   public FaceLayer(RenderLayerParent<S, M> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector collector, int packedLight, S state, float yRot, float xRot) {
      LivingEntity who = state.who;
      float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
      float headPitch = xRot;
      if (who instanceof Faced лицастый && !state.isInvisible) {
         Eyes глаза = лицастый.eyes();
         Face face = глаза.face();
         if (face != null) {
            double scale = face.spread() / 900.0;
            int light = 15728880;
            float blink = глаза.blinkAmount();
            pose.pushPose();
            this.getParentModel().head.translateAndRotate(pose);
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(EYES), (spot, buffer) -> {
            Clip.Rect[] гдеГлаз = new Clip.Rect[2];
            Clip.Rect[] гдеЗрачок = new Clip.Rect[2];
            Vec3 точка = new Vec3(face.aimX(), face.aimY(), face.aimZ());
            int кто = глаза.цельКто();
            if (face.aiming() && кто >= 0) {
               Entity зверь = who.level().getEntity(кто);
               Vec3 голова = зверь == null ? null : зверь.getEyePosition(partialTick);
               if (голова != null) {
                  точка = голова;
               }
            }

            float[] цельЛ = this.куда(who, face, точка, true, partialTick, headPitch);
            float[] цельП = this.куда(who, face, точка, false, partialTick, headPitch);
            глаза.вестиЗрачки(цельЛ[0], цельЛ[1], цельП[0], цельП[1], face.eyeSpeed(), face.sweep());
            глаза.вестиРазмер(face.pupilW(), face.pupilH(), face.pupilTime());
            глаза.вестиВеки(face, face.lidTime());
            глаза.вестиВыходку(face);
            глаза.вестиПлавание(face);

            for (int e = 0; e < 2; e++) {
               boolean left = e == 0;
               Clip.Rect eye = face.eye(left);
               float up = Math.min(100.0F, глаза.векоВерх(left) + глаза.выходкаВерх(left) + blink);
               float upTilt = глаза.наклонВерх(left) + глаза.выходкаНаклонВерх(left);
               float down = глаза.векоНиз(left) + глаза.выходкаНиз(left);
               float downTilt = глаза.наклонНиз(left) + глаза.выходкаНаклонНиз(left);
               double вылет = scale > 0.0 ? face.flare() / scale : 0.0;
               float ходХ = глаза.зрачокХ(left) + (глаза.плаваниеВбок() + глаза.выходкаВбок()) * face.sweep();
               if (face.aiming()) {
                  ходХ = зажать(ходХ, face);
               }

               float ходУ = глаза.зрачокУ(left) + (глаза.плаваниеВвысь() + глаза.выходкаВвысь()) * face.sweep();
               float щель = глаза.выходкаЩель();
               float зрачокШ = глаза.ширинаЗрачка() + (28.0F - глаза.ширинаЗрачка()) * щель;
               float зрачокВ = глаза.высотаЗрачка() + (293.0F - глаза.высотаЗрачка()) * щель;
               float шире = 1.0F + 0.35F * глаза.выходкаШире();
               зрачокШ *= шире;
               зрачокВ *= шире;
               Clip.Rect pupil = Clip.pupil(eye, ходХ, ходУ, зрачокШ, зрачокВ, вылет * face.reach(), left);
               гдеГлаз[e] = eye;
               гдеЗрачок[e] = pupil;
               List<Clip.Point> window = Clip.window(eye, up, upTilt, down, downTilt);
               double запас = eye.h() * 0.5 / 100.0;
               List<Clip.Point> окноЗрачка = дляЗрачка(window, Clip.window(eye, up - 0.5F, upTilt, down - 0.5F, downTilt), запас);
               if (window.size() >= 3) {
                  float back = -4.0F - face.ahead();
                  float z = back - face.thick();
                  float zУступа = z - face.bump();
                  this.fan(spot, buffer, window, eye, 0.0F, 0.0F, 176.0F, 252.0F, scale, face.lift(), z, light);
                  double кромка = left ? eye.x() : eye.right();
                  List<Clip.Point> крыло = List.of();
                  List<Clip.Point> крылоЗрачка = List.of();
                  if (вылет > 0.0 && face.flareH() > 0.0F) {
                     Clip.Rect сбоку = new Clip.Rect(left ? кромка - вылет : кромка, eye.midY() - face.flareH() / 2.0F, вылет, face.flareH());
                     крыло = Clip.window(сбоку, eye, up, upTilt, down, downTilt);
                     крылоЗрачка = дляЗрачка(крыло, Clip.window(сбоку, eye, up - 0.5F, upTilt, down - 0.5F, downTilt), запас);
                  }

                  FaceLayer.Ступенька ступенька = крыло.size() >= 3
                     ? new FaceLayer.Ступенька(кромка, eye.midY() - face.flareH() / 2.0F, eye.midY() + face.flareH() / 2.0F, face.rimWhole())
                     : null;
                  if (face.thick() > 0.0F) {
                     this.rim(
                        spot, buffer, window, eye, 0.0F, 0.0F, 176.0F, 252.0F, scale, face.lift(), z, back, light, pupil, face.rimPupil(), z - 0.1F, ступенька
                     );
                  }

                  if (крыло.size() >= 3) {
                     this.fan(spot, buffer, крыло, eye, 0.0F, 0.0F, 176.0F, 252.0F, scale, face.lift(), z, light);
                     this.rim(
                        spot,
                        buffer,
                        крыло,
                        eye,
                        0.0F,
                        0.0F,
                        176.0F,
                        252.0F,
                        scale,
                        face.lift(),
                        z,
                        back,
                        light,
                        кромка,
                        pupil,
                        face.rimPupil(),
                        z - 0.1F,
                        null
                     );
                  }

                  double верх = eye.midY() - face.band() / 2.0F;
                  double низ = eye.midY() + face.band() / 2.0F;
                  Clip.Rect линза = new Clip.Rect(
                     pupil.x() - face.lensPad(), pupil.y() - face.lensPad(), pupil.w() + 2.0F * face.lensPad(), pupil.h() + 2.0F * face.lensPad()
                  );
                  boolean поднимаем = face.bump() > 0.0F;
                  List<Clip.Point> уступ = List.of();
                  List<Clip.Point> уступНаВылете = List.of();
                  if (поднимаем && face.lensPupil()) {
                     уступ = Clip.inside(window, линза);
                     уступНаВылете = Clip.inside(крыло, линза);
                  } else if (поднимаем && face.band() > 0.0F) {
                     уступ = Clip.strip(window, верх, низ);
                  }

                  this.поднять(spot, buffer, уступ, eye, scale, face.lift(), zУступа, z, light, pupil, face.rimPupil(), zУступа - 0.1F);
                  this.поднять(spot, buffer, уступНаВылете, eye, scale, face.lift(), zУступа, z, light, pupil, face.rimPupil(), zУступа - 0.1F);
                  if (face.lensPupil() && поднимаем) {
                     this.зрачокНа(spot, buffer, Clip.inside(окноЗрачка, pupil), pupil, scale, face.lift(), zУступа - 0.1F, light);
                     this.зрачокНа(spot, buffer, Clip.inside(крылоЗрачка, pupil), pupil, scale, face.lift(), zУступа - 0.1F, light);
                     this.блики(spot, buffer, окноЗрачка, крылоЗрачка, pupil, face, scale, zУступа - 0.1F - 0.05F, light);
                  } else {
                     this.зрачокНа(spot, buffer, Clip.inside(крылоЗрачка, pupil), pupil, scale, face.lift(), z - 0.1F, light);
                     List<Clip.Point> seen = Clip.inside(окноЗрачка, pupil);
                     if (seen.size() >= 3) {
                        if (уступ.isEmpty()) {
                           this.fan(spot, buffer, seen, pupil, 176.0F, 0.0F, 80.0F, 80.0F, scale, face.lift(), z - 0.1F, light);
                           this.блики(spot, buffer, окноЗрачка, крылоЗрачка, pupil, face, scale, z - 0.1F - 0.05F, light);
                        } else {
                           this.зрачокНа(spot, buffer, Clip.strip(seen, верх, низ), pupil, scale, face.lift(), zУступа - 0.1F, light);
                           this.зрачокНа(spot, buffer, Clip.above(seen, верх), pupil, scale, face.lift(), z - 0.1F, light);
                           this.зрачокНа(spot, buffer, Clip.below(seen, низ), pupil, scale, face.lift(), z - 0.1F, light);
                           this.блики(spot, buffer, окноЗрачка, крылоЗрачка, pupil, face, scale, zУступа - 0.1F - 0.05F, light);
                        }
                     }
                  }
               }
            }

            });
            if (who instanceof BoryaEntity боря) {
               float м = боря.венаМасштаб();
               if (м > 0.0F) {
                  this.вена(pose, collector, м);
               }
            }

            pose.popPose();
         }
      }
   }

   private void вена(PoseStack pose, SubmitNodeCollector collector, float масштаб) {
      float h = 1.6F * масштаб / 2.0F;
      float z = -0.28875F;
      float x0 = (2.4F - h) / 16.0F;
      float x1 = (2.4F + h) / 16.0F;
      float y0 = (-6.4F - h) / 16.0F;
      float y1 = (-6.4F + h) / 16.0F;
      int light = 15728880;
      collector.submitCustomGeometry(pose, RenderTypes.entityCutout(VEIN), (spot, buffer) -> {
         buffer.addVertex(spot, x0, y0, z).setColor(-1).setUv(0.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(spot, 0.0F, 0.0F, -1.0F);
         buffer.addVertex(spot, x0, y1, z).setColor(-1).setUv(0.0F, 1.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(spot, 0.0F, 0.0F, -1.0F);
         buffer.addVertex(spot, x1, y1, z).setColor(-1).setUv(1.0F, 1.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(spot, 0.0F, 0.0F, -1.0F);
         buffer.addVertex(spot, x1, y0, z).setColor(-1).setUv(1.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(spot, 0.0F, 0.0F, -1.0F);
      });
   }

   private static List<Clip.Point> дляЗрачка(List<Clip.Point> строгое, List<Clip.Point> вольное, double запас) {
      if (строгое.size() >= 3 && вольное.size() >= 3) {
         double верх = 1.7976931348623157E308;
         double низ = -1.7976931348623157E308;

         for (Clip.Point т : строгое) {
            верх = Math.min(верх, т.y());
            низ = Math.max(низ, т.y());
         }

         List<Clip.Point> out = Clip.below(вольное, верх - запас);
         out = Clip.above(out, низ + запас);
         return out.size() < 3 ? строгое : out;
      } else {
         return строгое;
      }
   }

   private static double размерБлика(double ширинаЗрачка, double высотаЗрачка, Face лицо) {
      double доля = (ширинаЗрачка - лицо.glintFrom()) / 40.0;
      if (!(доля <= 0.0) && !(лицо.glintSize() <= 0.0F)) {
         double размер = ширинаЗрачка * лицо.glintSize() / 100.0 * Math.min(1.0, доля);
         return Math.min(размер, Math.min(ширинаЗрачка, высотаЗрачка) * 0.8);
      } else {
         return 0.0;
      }
   }

   private static Clip.Rect блик(Clip.Rect зрачок, double размер, Face лицо, boolean дальний) {
      double вбок = лицо.glintX() * (дальний ? -1 : 1);
      double ввысь = лицо.glintY() * (дальний ? -1 : 1);
      double сx = зрачок.midX() + вбок * (зрачок.w() - размер) / 2.0;
      double сy = зрачок.midY() + ввысь * (зрачок.h() - размер) / 2.0;
      return new Clip.Rect(сx - размер / 2.0, сy - размер / 2.0, размер, размер);
   }

   private void блики(
      Pose spot, VertexConsumer buffer, List<Clip.Point> окно, List<Clip.Point> крыло, Clip.Rect зрачок, Face лицо, double scale, float z, int light
   ) {
      double размер = размерБлика(зрачок.w(), зрачок.h(), лицо);
      if (!(размер <= 0.0)) {
         double[] размеры = лицо.glintSecond() > 0.0F ? new double[]{размер, размер * лицо.glintSecond() / 100.0} : new double[]{размер};

         for (int i = 0; i < размеры.length; i++) {
            if (!(размеры[i] <= 0.0)) {
               Clip.Rect где = блик(зрачок, размеры[i], лицо, i == 1);
               this.fan(spot, buffer, Clip.inside(окно, где), где, 176.0F, 80.0F, 40.0F, 40.0F, scale, лицо.lift(), z, light);
               this.fan(spot, buffer, Clip.inside(крыло, где), где, 176.0F, 80.0F, 40.0F, 40.0F, scale, лицо.lift(), z, light);
            }
         }
      }
   }

   private void fan(
      Pose spot,
      VertexConsumer buffer,
      List<Clip.Point> poly,
      Clip.Rect from,
      float u0,
      float v0,
      float uw,
      float vh,
      double scale,
      float lift,
      float z,
      int light
   ) {
      for (int i = 2; i < poly.size(); i++) {
         this.put(spot, buffer, poly.get(0), from, u0, v0, uw, vh, scale, lift, z, light);
         this.put(spot, buffer, poly.get(i - 1), from, u0, v0, uw, vh, scale, lift, z, light);
         this.put(spot, buffer, poly.get(i), from, u0, v0, uw, vh, scale, lift, z, light);
         this.put(spot, buffer, poly.get(i), from, u0, v0, uw, vh, scale, lift, z, light);
      }
   }

   private float[] куда(LivingEntity who, Face face, Vec3 точка, boolean left, float partialTick, float headPitch) {
      if (!face.aiming()) {
         return new float[]{face.pupilX(), face.pupilY()};
      } else {
         float[] углы = Aim.pupil(
            Mth.lerp((double)partialTick, who.xo, who.getX()),
            Mth.lerp((double)partialTick, who.yo, who.getY()) + 1.501,
            Mth.lerp((double)partialTick, who.zo, who.getZ()),
            точка.x,
            точка.y,
            точка.z,
            Mth.rotLerp(partialTick, who.yHeadRotO, who.yHeadRot),
            headPitch,
            face.eyeSideX(left),
            face.eyeSideY(left),
            face.sweep()
         );
         return new float[]{зажать(углы[0], face), углы[1]};
      }
   }

   private static float зажать(float вбок, Face face) {
      float предел = face.pupilReach() * face.sweep();
      return Math.max(-предел, Math.min(предел, вбок));
   }

   private static double загнуть(double что, double от, double до) {
      if (что < от) {
         return от + (от - что) * 0.05;
      } else {
         return что > до ? до - (что - до) * 0.05 : что;
      }
   }

   private void поднять(
      Pose spot,
      VertexConsumer buffer,
      List<Clip.Point> кусок,
      Clip.Rect eye,
      double scale,
      float lift,
      float верх,
      float низ,
      int light,
      Clip.Rect зрачок,
      boolean зрачкомТоже,
      float передЗрачка
   ) {
      if (кусок.size() >= 3) {
         this.fan(spot, buffer, кусок, eye, 0.0F, 0.0F, 176.0F, 252.0F, scale, lift, верх, light);
         this.rim(spot, buffer, кусок, eye, 0.0F, 0.0F, 176.0F, 252.0F, scale, lift, верх, низ, light, зрачок, зрачкомТоже, передЗрачка, null);
      }
   }

   private void зрачокНа(Pose spot, VertexConsumer buffer, List<Clip.Point> кусок, Clip.Rect pupil, double scale, float lift, float z, int light) {
      if (кусок.size() >= 3) {
         this.fan(spot, buffer, кусок, pupil, 176.0F, 0.0F, 80.0F, 80.0F, scale, lift, z, light);
      }
   }

   private void rim(
      Pose spot,
      VertexConsumer buffer,
      List<Clip.Point> poly,
      Clip.Rect from,
      float u0,
      float v0,
      float uw,
      float vh,
      double scale,
      float lift,
      float front,
      float back,
      int light,
      Clip.Rect зрачок,
      boolean зрачкомТоже,
      float передЗрачка,
      FaceLayer.Ступенька ступенька
   ) {
      this.rim(spot, buffer, poly, from, u0, v0, uw, vh, scale, lift, front, back, light, 0.0 / 0.0, зрачок, зрачкомТоже, передЗрачка, ступенька);
   }

   private void rim(
      Pose spot,
      VertexConsumer buffer,
      List<Clip.Point> poly,
      Clip.Rect from,
      float u0,
      float v0,
      float uw,
      float vh,
      double scale,
      float lift,
      float front,
      float back,
      int light,
      double пропустить,
      Clip.Rect зрачок,
      boolean зрачкомТоже,
      float передЗрачка,
      FaceLayer.Ступенька ступенька
   ) {
      for (int i = 0; i < poly.size(); i++) {
         Clip.Point a = poly.get(i);
         Clip.Point b = poly.get((i + 1) % poly.size());
         double dx = b.x() - a.x();
         double dy = b.y() - a.y();
         double длина = Math.hypot(dx, dy);
         if (!(длина < 1.0E-6) && (Double.isNaN(пропустить) || !(Math.abs(a.x() - пропустить) < 1.0E-6) || !(Math.abs(b.x() - пропустить) < 1.0E-6))) {
            float nx = (float)(dy / длина);
            float ny = (float)(-dx / длина);
            if (ступенька != null && Math.abs(a.x() - ступенька.кромка()) < 1.0E-6 && Math.abs(b.x() - ступенька.кромка()) < 1.0E-6) {
               this.ступенькой(spot, buffer, a, b, ступенька, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny, зрачок, зрачкомТоже, передЗрачка);
            } else {
               double[] кусок = зрачкомТоже && зрачок != null ? Clip.onSegment(a, b, зрачок) : null;
               if (кусок == null) {
                  this.стенка(spot, buffer, a, b, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny);
               } else {
                  Clip.Point с0 = Clip.along(a, b, кусок[0]);
                  Clip.Point с1 = Clip.along(a, b, кусок[1]);
                  if (кусок[0] > 1.0E-6) {
                     this.стенка(spot, buffer, a, с0, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny);
                  }

                  this.стенка(spot, buffer, с0, с1, зрачок, 176.0F, 0.0F, 80.0F, 80.0F, scale, lift, передЗрачка, back, light, nx, ny);
                  if (кусок[1] < 0.999999) {
                     this.стенка(spot, buffer, с1, b, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny);
                  }
               }
            }
         }
      }
   }

   private void ступенькой(
      Pose spot,
      VertexConsumer buffer,
      Clip.Point a,
      Clip.Point b,
      FaceLayer.Ступенька с,
      Clip.Rect from,
      float u0,
      float v0,
      float uw,
      float vh,
      double scale,
      float lift,
      float front,
      float back,
      int light,
      float nx,
      float ny,
      Clip.Rect зрачок,
      boolean зрачкомТоже,
      float передЗрачка
   ) {
      double[] полоса = Clip.band(a, b, с.верх(), с.низ());

      for (double[] край : new double[][]{{0.0, полоса[0]}, {полоса[1], 1.0}}) {
         if (!(край[1] - край[0] < 1.0E-6)) {
            Clip.Point п0 = Clip.along(a, b, край[0]);
            Clip.Point п1 = Clip.along(a, b, край[1]);
            double[] накрыт = зрачкомТоже && зрачок != null ? Clip.onSegment(п0, п1, зрачок) : null;
            if (накрыт == null) {
               this.стенка(spot, buffer, п0, п1, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny);
            } else if (с.целиком()) {
               if (Clip.wholeOn(п0, п1, зрачок)) {
                  this.стенка(spot, buffer, п0, п1, зрачок, 176.0F, 0.0F, 80.0F, 80.0F, scale, lift, передЗрачка, back, light, nx, ny);
               } else {
                  this.стенка(spot, buffer, п0, п1, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny);
               }
            } else {
               Clip.Point с0 = Clip.along(п0, п1, накрыт[0]);
               Clip.Point с1 = Clip.along(п0, п1, накрыт[1]);
               if (накрыт[0] > 1.0E-6) {
                  this.стенка(spot, buffer, п0, с0, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny);
               }

               this.стенка(spot, buffer, с0, с1, зрачок, 176.0F, 0.0F, 80.0F, 80.0F, scale, lift, передЗрачка, back, light, nx, ny);
               if (накрыт[1] < 0.999999) {
                  this.стенка(spot, buffer, с1, п1, from, u0, v0, uw, vh, scale, lift, front, back, light, nx, ny);
               }
            }
         }
      }
   }

   private void стенка(
      Pose spot,
      VertexConsumer buffer,
      Clip.Point a,
      Clip.Point b,
      Clip.Rect from,
      float u0,
      float v0,
      float uw,
      float vh,
      double scale,
      float lift,
      float front,
      float back,
      int light,
      float nx,
      float ny
   ) {
      if (!(Math.hypot(b.x() - a.x(), b.y() - a.y()) < 1.0E-6)) {
         double вглубь = 0.04 * Math.min(from.w(), from.h());
         Clip.Point аГлубже = new Clip.Point(a.x() - nx * вглубь, a.y() - ny * вглубь);
         Clip.Point бГлубже = new Clip.Point(b.x() - nx * вглубь, b.y() - ny * вглубь);
         this.put(spot, buffer, a, a, from, u0, v0, uw, vh, scale, lift, front, light, nx, ny, 0.0F);
         this.put(spot, buffer, b, b, from, u0, v0, uw, vh, scale, lift, front, light, nx, ny, 0.0F);
         this.put(spot, buffer, b, бГлубже, from, u0, v0, uw, vh, scale, lift, back, light, nx, ny, 0.0F);
         this.put(spot, buffer, a, аГлубже, from, u0, v0, uw, vh, scale, lift, back, light, nx, ny, 0.0F);
      }
   }

   private void put(
      Pose spot, VertexConsumer buffer, Clip.Point point, Clip.Rect from, float u0, float v0, float uw, float vh, double scale, float lift, float z, int light
   ) {
      this.put(spot, buffer, point, point, from, u0, v0, uw, vh, scale, lift, z, light, 0.0F, 0.0F, -1.0F);
   }

   private void put(
      Pose spot,
      VertexConsumer buffer,
      Clip.Point место,
      Clip.Point откуда,
      Clip.Rect from,
      float u0,
      float v0,
      float uw,
      float vh,
      double scale,
      float lift,
      float z,
      int light,
      float nx,
      float ny,
      float nz
   ) {
      float x = (float)((место.x() - 450.0) * scale);
      float y = (float)((место.y() - 210.0) * scale) + -4.0F - lift;
      double ux = загнуть(откуда.x(), from.x(), from.right());
      double uy = загнуть(откуда.y(), from.y(), from.bottom());
      float u = (u0 + (float)((ux - from.x()) / from.w()) * uw) / 256.0F;
      float v = (v0 + (float)((uy - from.y()) / from.h()) * vh) / 256.0F;
      buffer.addVertex(spot, x / 16.0F, y / 16.0F, z / 16.0F)
         .setColor(-1)
         .setUv(u, v)
         .setOverlay(OverlayTexture.NO_OVERLAY)
         .setLight(light)
         .setNormal(spot, nx, ny, nz);
   }

   @Environment(EnvType.CLIENT)
   private record Ступенька(double кромка, double верх, double низ, boolean целиком) {
   }
}
