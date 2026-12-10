package net.donila.friend.client.skills;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Общая кисть для экранов Бори: произвольный четырёхугольник с текстурой, цветом и режимом смешивания. */
public final class Brush {
   public static final int ПРЕМУЛЬТ = 0;
   public static final int СЛОЖИТЬ = 1;
   public static final int УМНОЖИТЬ = 2;
   public static final int ПРЯМОЙ = 3;
   public static final int ЭКРАН = 4;

   private static RenderPipeline обычный;
   private static RenderPipeline сложение;
   private static RenderPipeline умножение;
   private static RenderPipeline прямой;
   private static RenderPipeline экран;

   /** Текущий кадр GUI: выставляется в начале отрисовки каждого экрана навыков. */
   public static GuiGraphicsExtractor тек;

   /** Как в старых версиях: цвет без альфы считается непрозрачным. */
   public static double гс(com.mojang.blaze3d.platform.Window w) {
      return (double)w.getGuiScale();
   }

   public static int цвет(int c) {
      return (c & 0xFC000000) == 0 ? c | 0xFF000000 : c;
   }

   public static Matrix4f база() {
      return база(тек);
   }

   private Brush() {
   }

   /** Заменяет прежний g.drawManaged(...): просто выполняет код. */
   public static void run(Runnable r) {
      r.run();
   }

   /** Тёмная подложка подсказки с рамкой. */
   public static void подложка(GuiGraphicsExtractor g, int x, int y, int w, int h, int ignored) {
      g.fill(x - 3, y - 3, x + w + 3, y + h + 3, 0xF0100010);
      g.outline(x - 3, y - 3, w + 6, h + 6, 0xFF3A1A6E);
   }

   private static RenderPipeline конвейер(int режим) {
      if (режим == СЛОЖИТЬ) {
         if (сложение == null) {
            сложение = собрать("brush_add", new BlendFunction(BlendFactor.ONE, BlendFactor.ONE));
         }

         return сложение;
      } else if (режим == УМНОЖИТЬ) {
         if (умножение == null) {
            умножение = собрать("brush_mul", new BlendFunction(BlendFactor.DST_COLOR, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE));
         }

         return умножение;
      } else if (режим == ПРЯМОЙ) {
         if (прямой == null) {
            прямой = собрать("brush_alpha", BlendFunction.TRANSLUCENT);
         }

         return прямой;
      } else if (режим == ЭКРАН) {
         if (экран == null) {
            экран = собрать("brush_screen", new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_COLOR, BlendFactor.ZERO, BlendFactor.ONE));
         }

         return экран;
      } else {
         if (обычный == null) {
            обычный = собрать("brush_premult", new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA));
         }

         return обычный;
      }
   }

   private static RenderPipeline собрать(String имя, BlendFunction смесь) {
      return RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
         .withLocation(Identifier.fromNamespaceAndPath("mcfriend", имя))
         .withColorTargetState(new ColorTargetState(смесь))
         .build();
   }

   /** Матрица 4x4 из текущей позиции GUI: с ней можно считать наклон в 3D и сразу получить экранные точки. */
   public static Matrix4f база(GuiGraphicsExtractor g) {
      Matrix3x2fc p = g.pose();
      return new Matrix4f(
         p.m00(), p.m01(), 0.0F, 0.0F,
         p.m10(), p.m11(), 0.0F, 0.0F,
         0.0F, 0.0F, 1.0F, 0.0F,
         p.m20(), p.m21(), 0.0F, 1.0F
      );
   }

   /** Прямоугольник x0..x1, y0..y1 под матрицей м, весь текстурой, цвет c = argb (предумноженный, если режим так требует). */
   public static void квад(GuiGraphicsExtractor g, Matrix4f м, Identifier текстура, boolean гладко, float x0, float y0, float x1, float y1, float r, float gg, float b, float a, int режим) {
      квад(g, м, текстура, гладко, x0, y0, x1, y1, 0.0F, 0.0F, 1.0F, 1.0F, r, gg, b, a, режим);
   }

   public static void квад(
      GuiGraphicsExtractor g, Matrix4f м, Identifier текстура, boolean гладко,
      float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1,
      float r, float gg, float b, float a, int режим
   ) {
      float[] px = new float[4];
      float[] py = new float[4];
      float[][] углы = {{x0, y0}, {x0, y1}, {x1, y1}, {x1, y0}};
      Vector4f v = new Vector4f();

      for (int i = 0; i < 4; i++) {
         v.set(углы[i][0], углы[i][1], 0.0F, 1.0F);
         м.transform(v);
         float w = v.w == 0.0F ? 1.0F : v.w;
         px[i] = v.x / w;
         py[i] = v.y / w;
      }

      float[] us = {u0, u0, u1, u1};
      float[] vs = {v0, v1, v1, v0};
      int цвет = argb(r, gg, b, a);
      GpuTextureView вид = null;
      GpuSampler сэмплер = null;
      if (текстура != null) {
         var т = Minecraft.getInstance().getTextureManager().getTexture(текстура);
         вид = т.getTextureView();
         сэмплер = RenderSystem.getSamplerCache().getClampToEdge(гладко ? FilterMode.LINEAR : FilterMode.NEAREST);
      }

      TextureSetup настройка = вид == null ? TextureSetup.noTexture() : TextureSetup.singleTexture(вид, сэмплер);
      ScreenRectangle рамка = g.scissorStack.peek();
      g.guiRenderState.addGuiElement(new Квад(конвейер(режим), настройка, px, py, us, vs, цвет, рамка));
   }

   public static int argb(float r, float g, float b, float a) {
      return clamp(a) << 24 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
   }

   private static int clamp(float f) {
      return Math.max(0, Math.min(255, Math.round(f * 255.0F)));
   }

   private record Квад(
      RenderPipeline pipeline, TextureSetup textureSetup, float[] px, float[] py, float[] us, float[] vs, int цвет, ScreenRectangle scissorArea
   ) implements GuiElementRenderState {
      @Override
      public void buildVertices(VertexConsumer buffer) {
         for (int i = 0; i < 4; i++) {
            buffer.addVertex(this.px[i], this.py[i], 0.0F).setUv(this.us[i], this.vs[i]).setColor(this.цвет);
         }
      }

      @Override
      public ScreenRectangle bounds() {
         float x0 = Math.min(Math.min(this.px[0], this.px[1]), Math.min(this.px[2], this.px[3]));
         float y0 = Math.min(Math.min(this.py[0], this.py[1]), Math.min(this.py[2], this.py[3]));
         float x1 = Math.max(Math.max(this.px[0], this.px[1]), Math.max(this.px[2], this.px[3]));
         float y1 = Math.max(Math.max(this.py[0], this.py[1]), Math.max(this.py[2], this.py[3]));
         ScreenRectangle r = new ScreenRectangle((int)Math.floor(x0), (int)Math.floor(y0), (int)Math.ceil(x1 - x0) + 1, (int)Math.ceil(y1 - y0) + 1);
         return this.scissorArea != null ? this.scissorArea.intersection(r) : r;
      }
   }
}
