package fun.enoughvisuals.systems.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudDesignSlotStyleTest {
    @Test
    void baseSlotKeepsInventoryGeometryAndDarkLayerOrder() {
        HudDesign.ItemSlotStyle style = HudDesign.itemSlotStyle(18f, 1f);

        assertEquals(18f, style.size(), 1.0e-6f);
        assertEquals(5.931818f, style.radius(), 1.0e-5f);
        assertEquals(0.613636f, style.inset(), 1.0e-5f);
        assertEquals(16.772728f, style.insetSize(), 1.0e-5f);
        assertEquals(5.318182f, style.insetRadius(), 1.0e-5f);
        assertEquals(0.72f, style.blurAlpha(), 1.0e-6f);
        assertEquals(0.34f, style.glassTintAlpha(), 1.0e-6f);
        assertEquals(0.90f, style.insetAlpha(), 1.0e-6f);
        float combinedDarkOpacity = 1f
                - (1f - style.glassTintAlpha()) * (1f - style.insetAlpha());
        assertEquals(0.934f, combinedDarkOpacity, 1.0e-6f);
        assertEquals(0.45f, style.outlineWidth(), 1.0e-6f);
        assertEquals(0.78f, style.outlineAlpha(), 1.0e-6f);
        assertEquals(0xFF121214, HudDesign.ITEM_SLOT_COLOR);
        assertTrue(style.radius() <= style.size() * 0.5f);
        assertTrue(style.insetRadius() <= style.insetSize() * 0.5f);
    }

    @Test
    void slotGeometryScalesUniformlyAndAlphaIsClamped() {
        HudDesign.ItemSlotStyle style = HudDesign.itemSlotStyle(36f, 2f);

        assertEquals(11.863636f, style.radius(), 1.0e-5f);
        assertEquals(1.227273f, style.inset(), 1.0e-5f);
        assertEquals(33.545456f, style.insetSize(), 1.0e-5f);
        assertEquals(10.636364f, style.insetRadius(), 1.0e-5f);
        assertEquals(1f, style.alpha(), 1.0e-6f);
        assertEquals(0.72f, style.blurAlpha(), 1.0e-6f);
    }
}
