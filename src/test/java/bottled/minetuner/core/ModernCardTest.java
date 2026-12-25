package bottled.minetuner.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ModernCardTest {

    private static void assertAllQuadsFaceForward(ShapeMesh m) {
        assertEquals(0, m.vertexCount() % 4);
        for (int q = 0; q < m.vertexCount(); q += 4) {
            float area = 0;
            for (int i = 0; i < 4; i++) {
                int a = q + i, b = q + (i + 1) % 4;
                area += m.x(a) * m.y(b) - m.x(b) * m.y(a);
            }
            assertTrue(area < 0, "quad " + q / 4);
        }
    }

    @Test
    void roundedRectEdgesSitExactlyOnCoordinateLengthOne() {
        ShapeMesh m = new ShapeMesh();
        m.roundedRect(10, 20, 100, 50, 16, -1);
        assertAllQuadsFaceForward(m);
        assertEquals(9 * 4, m.vertexCount());
        // Outer vertices lie 1 px outside, where the coordinate is (r + 1) / r.
        assertEquals(9f, m.minX());
        assertEquals(111f, m.maxX());
        for (int i = 0; i < m.vertexCount(); i++) {
            if (m.x(i) == 9f) assertEquals(17f / 16f, Math.abs(m.u(i)), 1e-6f);
        }
    }

    @Test
    void linesInEveryDirectionFaceForward() {
        ShapeMesh m = new ShapeMesh();
        for (int angle = 0; angle < 360; angle += 30) {
            double a = Math.toRadians(angle);
            m.line(50, 50, 50 + (float) Math.cos(a) * 20, 50 + (float) Math.sin(a) * 20, 2, -1);
        }
        m.line(5, 5, 5, 5, 4, -1); // a dot
        m.solid(0, 0, 4, 4, -1, 0);
        assertAllQuadsFaceForward(m);
    }

    @Test
    void meshGrowsPastItsInitialCapacity() {
        ShapeMesh m = new ShapeMesh();
        for (int i = 0; i < 500; i++) m.solid(i, 0, i + 1, 10, -1, -1);
        assertEquals(2000, m.vertexCount());
        assertEquals(500f, m.maxX());
    }

    @Test
    void cardAlignsValuesRightAndPadsEvenly() {
        ModernLayout layout = ModernLayout.of(1f);
        ModernLayout.Card card = layout.place(List.of(
                ModernLayout.Row.text(new int[]{30, 40}, true),
                ModernLayout.Row.text(new int[]{80, 20}, true),
                ModernLayout.Row.graph(160, 56)));
        assertEquals(160 + 24, card.width());
        assertEquals(12 + 28 + 4 + 28 + 8 + 56 + 12, card.height());
        assertEquals(card.width() - 12 - 40, card.runX()[0][1]);
        assertEquals(card.width() - 12 - 20, card.runX()[1][1]);
        assertEquals(layout.radius - layout.padding, layout.innerRadius);
    }

    @Test
    void sizeSnapsToAStepWithItsOwnFont() {
        assertEquals(16, ModernLayout.of(1.04f).labelPx);
        assertEquals(12, ModernLayout.of(0.1f).labelPx);
        assertEquals(44, ModernLayout.of(9f).valuePx);
        assertEquals(22, ModernLayout.of(Float.NaN).valuePx);
    }

    @Test
    void vanillaFontKeepsValuesLargerThanLabels() {
        for (float scale : new float[]{0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f}) {
            ModernLayout layout = ModernLayout.of(scale);
            assertTrue(layout.vanillaScale(true) > layout.vanillaScale(false), "scale " + scale);
        }
    }

    @Test
    void onlyProblemsAreColored() {
        assertEquals(ModernPalette.VALUE, ModernPalette.value(0xFF55FF55, 0xFF55FF55));
        assertEquals(ModernPalette.WARN, ModernPalette.value(0xFFFFFF55, 0xFFFFFF55));
        assertEquals(ModernPalette.BAD, ModernPalette.value(0xFFFFFFFF, 0xFFFF5555)); // template line
        assertEquals(ModernPalette.BAD, ModernPalette.value(0xFFFF5555, 0)); // MSPT
        assertEquals(0xFF123456, ModernPalette.value(0xFF123456, 0)); // user's own color
        assertEquals(ModernPalette.ACCENT, ModernPalette.graph(0xFF55FF55));
    }
}
