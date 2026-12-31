package bottled.minetuner.hud;

import bottled.minetuner.core.ShapeMesh;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

/** A {@link ShapeMesh} submitted to Minecraft's GUI renderer. */
record ShapeElement(Matrix3x2f matrix, ShapeMesh mesh, ScreenRectangle bounds, ScreenRectangle scissorArea)
        implements GuiElementRenderState {

    private static final GuiPipeline PIPELINE = GuiPipeline.of(ShapeElement::createPipeline);

    private static RenderPipeline createPipeline() {
        Identifier shader = Identifier.fromNamespaceAndPath("minetuner", "core/shape");
        return RenderPipeline.builder()
                .withBindGroupLayout(BindGroupLayouts.GLOBALS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withVertexShader(shader)
                .withFragmentShader(shader)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withLocation(Identifier.fromNamespaceAndPath("minetuner", "shape"))
                .build();
    }

    /** Adds the mesh under the current pose. */
    static void submit(GuiGraphicsExtractor graphics, ShapeMesh mesh) {
        submit(graphics, mesh, null);
    }

    /** As above, clipped to {@code scissor} (GUI pixels) if not null. */
    static void submit(GuiGraphicsExtractor graphics, ShapeMesh mesh, ScreenRectangle scissor) {
        if (mesh.vertexCount() == 0) return;
        mesh.fade(ListFade.alpha());
        Matrix3x2f matrix = new Matrix3x2f(graphics.pose());
        int x = (int) Math.floor(mesh.minX());
        int y = (int) Math.floor(mesh.minY());
        ScreenRectangle bounds = new ScreenRectangle(x, y,
                (int) Math.ceil(mesh.maxX()) - x, (int) Math.ceil(mesh.maxY()) - y)
                .transformMaxBounds(matrix);
        if (scissor != null) bounds = scissor.intersection(bounds);
        if (bounds == null) return; // entirely clipped away
        graphics.guiRenderState.addGuiElement(new ShapeElement(matrix, mesh, bounds, scissor));
    }

    @Override
    public void buildVertices(VertexConsumer vertices) {
        for (int i = 0; i < mesh.vertexCount(); i++) {
            vertices.addVertexWith2DPose(matrix, mesh.x(i), mesh.y(i))
                    .setUv(mesh.u(i), mesh.v(i))
                    .setColor(mesh.color(i));
        }
    }

    @Override
    public GuiPipeline pipeline() {
        return PIPELINE;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }
}
