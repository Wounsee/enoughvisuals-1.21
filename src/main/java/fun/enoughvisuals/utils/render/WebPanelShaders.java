package fun.enoughvisuals.utils.render;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;

/** Analytic, derivative-antialiased silhouettes for spatial browser surfaces. */
public final class WebPanelShaders {
    private static final ShaderProgram COLOR = key("web_panel_sdf_color");
    private static final ShaderProgram TEXTURE = key("web_panel_sdf_texture");
    private static final ShaderProgram BLUR = key("web_panel_sdf_blur");
    private static final ShaderProgram CORNER = key("web_panel_sdf_corner");

    private WebPanelShaders() {
    }

    public static CompiledShaderProgram useColor(float width, float height, float radius) {
        return useColor(width, height, radius, 3.35f);
    }

    public static CompiledShaderProgram useColor(float width, float height, float radius, float exponent) {
        return useColor(width, height, radius, radius, exponent);
    }

    public static CompiledShaderProgram useTopRoundedColor(float width, float height, float radius,
                                                    float exponent) {
        return useColor(width, height, radius, 0.0f, exponent);
    }

    private static CompiledShaderProgram useColor(float width, float height, float topRadius,
                                          float bottomRadius, float exponent) {
        CompiledShaderProgram shader = configure(RenderSystem.setShader(COLOR), width, height,
                topRadius, exponent);
        if (shader == null) return null;
        Uniform bottom = shader.getUniform("BottomRadius");
        if (bottom != null) bottom.set(bottomRadius);
        return shader;
    }

    public static CompiledShaderProgram useTexture(float width, float height, float radius) {
        return configure(RenderSystem.setShader(TEXTURE), width, height, radius, 3.35f);
    }

    public static CompiledShaderProgram useBlur(float width, float height, float radius) {
        return configure(RenderSystem.setShader(BLUR), width, height, radius, 3.35f);
    }

    public static CompiledShaderProgram useCorner(float width, float height, float radius,
                                          float thickness, float padding, boolean rightSide) {
        CompiledShaderProgram shader = configure(RenderSystem.setShader(CORNER), width, height, radius, 2.0f);
        if (shader == null) return null;
        Uniform stroke = shader.getUniform("Thickness");
        if (stroke != null) stroke.set(thickness);
        Uniform inset = shader.getUniform("Padding");
        if (inset != null) inset.set(padding);
        Uniform side = shader.getUniform("RightSide");
        if (side != null) side.set(rightSide ? 1 : 0);
        return shader;
    }

    private static CompiledShaderProgram configure(CompiledShaderProgram shader, float width, float height,
                                           float radius, float shapeExponent) {
        if (shader == null) return null;
        Uniform size = shader.getUniform("Size");
        if (size != null) size.set(width, height);
        Uniform corner = shader.getUniform("Radius");
        if (corner != null) corner.set(radius);
        Uniform exponent = shader.getUniform("Exponent");
        if (exponent != null) exponent.set(shapeExponent);
        return shader;
    }

    private static ShaderProgram key(String name) {
        return new ShaderProgram(
                ResourceLocation.fromNamespaceAndPath("enough", "core/" + name),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                ShaderDefines.EMPTY
        );
    }
}
