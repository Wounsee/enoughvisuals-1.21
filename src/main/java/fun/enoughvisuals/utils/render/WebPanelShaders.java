package fun.enoughvisuals.utils.render;

/**
 * Web panel SDF/blur shader passes use the removed compiled-shader API.
 * These effects remain inactive until registered as Minecraft 26.3 RenderPipelines.
 */
public final class WebPanelShaders {
    private WebPanelShaders() {
    }

    public static void useColor(float width, float height, float radius) {
    }

    public static void useColor(float width, float height, float radius, float exponent) {
    }

    public static void useTopRoundedColor(float width, float height, float radius, float exponent) {
    }

    public static void useTexture(float width, float height, float radius) {
    }

    public static void useBlur(float width, float height, float radius) {
    }

    public static void useCorner(float width, float height, float radius,
                                 float thickness, float padding, boolean rightSide) {
    }
}
