package cc.swelink.renderer;

import cc.swelink.Paradox;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Optional;

public final class Pipelines {
    static final GuiPipeline GUI_FADE_MARKER = marker("gui_fade_marker");
    static final GuiPipeline GUI_BLUR_MARKER = marker("gui_blur_marker");
    static final GuiPipeline GUI_FADE_OVERLAY = gui("gui_fade_overlay",
            Identifier.withDefaultNamespace("core/position_tex_color"), Paradox.id("core/gui_fade"),
            DefaultVertexFormat.POSITION_TEX_COLOR, GuiPipeline.TEXTURED);
    static final RenderPipeline.Snippet LIGHTNING_SNIPPET = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withVertexShader("core/rendertype_lightning").withFragmentShader("core/rendertype_lightning")
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(DepthStencilState.DEFAULT).buildSnippet();
    static final RenderPipeline.Snippet ENTITY_SNIPPET = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withVertexShader("core/entity").withFragmentShader("core/entity")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withBindGroupLayout(BindGroupLayouts.LIGHTING).withBindGroupLayout(BindGroupLayouts.SAMPLER2).buildSnippet();
    static final VertexFormat SDF_FORMAT = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("Color", GpuFormat.RGBA8_UNORM)
            .addAttribute("UV0", GpuFormat.RG32_FLOAT)
            .addAttribute("UV3", GpuFormat.RG32_FLOAT)
            .addAttribute("UV1", GpuFormat.RG16_SINT)
            .addAttribute("UV2", GpuFormat.RG16_SINT).build();
    static final GuiPipeline SDF = gui("sdf", Paradox.id("core/sdf"), Paradox.id("core/sdf"), SDF_FORMAT, GuiPipeline.DEFAULT);
    static final GuiPipeline TEXT = gui("text", Identifier.withDefaultNamespace("core/position_tex_color"), Paradox.id("core/text"),
            DefaultVertexFormat.POSITION_TEX_COLOR, GuiPipeline.TEXTURED);
    static final GuiPipeline ICON = gui("icon", Identifier.withDefaultNamespace("core/position_tex_color"),
            Paradox.id("core/icon"), DefaultVertexFormat.POSITION_TEX_COLOR, GuiPipeline.TEXTURED);
    public static final GuiPipeline ITEM = gui("item", Identifier.withDefaultNamespace("core/position_tex_color"),
            Paradox.id("core/item"), DefaultVertexFormat.POSITION_TEX_COLOR, GuiPipeline.TEXTURED_PREMULTIPLIED_ALPHA);
    static final GuiPipeline ROUNDED_BLUR = gui("rounded_blur", Paradox.id("core/rounded_blur"),
            Paradox.id("core/rounded_blur"), SDF_FORMAT, GuiPipeline.TEXTURED);
    static final GuiPipeline FROSTED_GLASS = gui("frosted_glass", Paradox.id("core/rounded_blur"),
            Paradox.id("core/frosted_glass"), SDF_FORMAT, GuiPipeline.TEXTURED);
    static final GuiPipeline CONTENT_BLUR = GuiPipeline.of(() -> build("content_blur",
            Identifier.withDefaultNamespace("core/position_tex_color"), Paradox.id("core/content_blur"),
            DefaultVertexFormat.POSITION_TEX_COLOR, GuiPipeline.TEXTURED.pipeline(), BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2));
    static final GuiPipeline ROUNDED_TEXTURE = gui("rounded_texture", Paradox.id("core/rounded_texture"),
            Paradox.id("core/rounded_blur"), SDF_FORMAT, GuiPipeline.TEXTURED);
    static final GuiPipeline COLOR_FIELD = gui("color_field", Paradox.id("core/rounded_texture"),
            Paradox.id("core/color_field"), SDF_FORMAT, GuiPipeline.DEFAULT);
    static final GuiPipeline HUE_BAR = gui("hue_bar", Paradox.id("core/rounded_texture"),
            Paradox.id("core/hue_bar"), SDF_FORMAT, GuiPipeline.DEFAULT);

    private static GuiPipeline marker(String name) {
        return GuiPipeline.of(() -> {
            var base = GuiPipeline.DEFAULT.pipeline();
            return build(name, base.getShaders().get(ShaderType.VERTEX), base.getShaders().get(ShaderType.FRAGMENT),
                    base.getVertexFormatBinding(0), base);
        });
    }

    private static GuiPipeline gui(String name, Identifier vertex, Identifier fragment, VertexFormat format, GuiPipeline base) {
        return GuiPipeline.of(() -> build(name, vertex, fragment, format, base.pipeline()));
    }

    private static RenderPipeline build(String name, Identifier vertex, Identifier fragment, VertexFormat format, RenderPipeline base) {
        return build(name, vertex, fragment, format, base, BindGroupLayouts.SAMPLER0);
    }

    private static RenderPipeline build(String name, Identifier vertex, Identifier fragment, VertexFormat format, RenderPipeline base,
                                        BindGroupLayout samplers) {
        var builder = RenderPipeline.builder().withLocation(Paradox.id("pipeline/" + name))
                .withVertexShader(vertex)
                .withFragmentShader(fragment).withVertexBinding(0, format)
                .withPrimitiveTopology(PrimitiveTopology.QUADS).withCull(false)
                .withDepthStencilState(Optional.ofNullable(base.getDepthStencilState()))
                .withColorTargetState(base.getColorTargetStates().getFirst());
        for (var layout : base.getBindGroupLayouts()) {
            builder.withBindGroupLayout(layout == BindGroupLayouts.SAMPLER0 ? samplers : layout);
        }
        return builder.build();
    }

    private Pipelines() {
    }
}
