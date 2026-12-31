package bottled.minetuner.core;

import java.util.Arrays;

/**
 * Quads for anti-aliased rounded rectangles and lines. Each vertex carries a coordinate
 * whose length is 1 exactly on the shape's edge; the fragment shader turns that into
 * per-pixel coverage, so no uniforms or textures are needed. Units are screen pixels.
 */
public final class ShapeMesh {

    /** Extra geometry outside each edge for the anti-aliasing falloff. */
    private static final float PAD = 1f;
    /** x, y, u, v per vertex. */
    public static final int FLOATS_PER_VERTEX = 4;

    private float[] data = new float[256];
    private int[] colors = new int[64];
    private int vertices;
    private final float[] scratchX = new float[4];
    private final float[] scratchY = new float[4];

    private float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE;
    private float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

    public ShapeMesh() {
    }

    /** Sized for about this many vertices, so that a large mesh isn't copied as it grows. */
    public ShapeMesh(int expectedVertices) {
        if (expectedVertices > colors.length) {
            colors = new int[expectedVertices];
            data = new float[expectedVertices * FLOATS_PER_VERTEX];
        }
    }

    /** Multiplies every vertex's alpha. */
    public void fade(float alpha) {
        if (alpha >= 1f) return;
        for (int i = 0; i < vertices; i++) colors[i] = Fade.apply(colors[i], alpha);
    }

    public int vertexCount() {
        return vertices;
    }

    public float x(int i) {
        return data[i * FLOATS_PER_VERTEX];
    }

    public float y(int i) {
        return data[i * FLOATS_PER_VERTEX + 1];
    }

    public float u(int i) {
        return data[i * FLOATS_PER_VERTEX + 2];
    }

    public float v(int i) {
        return data[i * FLOATS_PER_VERTEX + 3];
    }

    public int color(int i) {
        return colors[i];
    }

    public float minX() {
        return minX;
    }

    public float minY() {
        return minY;
    }

    public float maxX() {
        return maxX;
    }

    public float maxY() {
        return maxY;
    }

    public void roundedRect(float x, float y, float w, float h, float radius, int color) {
        if (w <= 0 || h <= 0) return;
        float r = Math.max(0f, Math.min(radius, Math.min(w, h) / 2f));
        if (r < 0.5f) {
            solid(x, y, x + w, y + h, color, color);
            return;
        }
        float k = (r + PAD) / r;
        float[] xs = scratchX;
        float[] ys = scratchY;
        xs[0] = x - PAD;
        xs[1] = x + r;
        xs[2] = x + w - r;
        xs[3] = x + w + PAD;
        ys[0] = y - PAD;
        ys[1] = y + r;
        ys[2] = y + h - r;
        ys[3] = y + h + PAD;
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                quad(xs[i], ys[j], edge(i, k), edge(j, k),
                        xs[i], ys[j + 1], edge(i, k), edge(j + 1, k),
                        xs[i + 1], ys[j + 1], edge(i + 1, k), edge(j + 1, k),
                        xs[i + 1], ys[j], edge(i + 1, k), edge(j, k),
                        color, color);
            }
        }
    }

    /** A line with round ends, {@code width} pixels thick. */
    /** The corner-space coordinate of grid line {@code i}: k at the outer edges, 0 inside. */
    private static float edge(int i, float k) {
        return i == 0 || i == 3 ? k : 0f;
    }

    public void line(float x0, float y0, float x1, float y1, float width, int color) {
        float h = width / 2f;
        if (h <= 0f) return;
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        float tx = len < 1e-4f ? 1f : dx / len, ty = len < 1e-4f ? 0f : dy / len;
        float e = h + PAD, k = e / h;
        float nx = -ty * e, ny = tx * e;
        float ex = tx * e, ey = ty * e;

        if (len >= 1e-4f) {
            quad(x0 + nx, y0 + ny, k, 0, x0 - nx, y0 - ny, -k, 0,
                    x1 - nx, y1 - ny, -k, 0, x1 + nx, y1 + ny, k, 0, color, color);
        }
        quad(x0 + nx, y0 + ny, k, 0, x0 - nx, y0 - ny, -k, 0,
                x0 - nx - ex, y0 - ny - ey, -k, k, x0 + nx - ex, y0 + ny - ey, k, k, color, color);
        quad(x1 + nx, y1 + ny, k, 0, x1 - nx, y1 - ny, -k, 0,
                x1 - nx + ex, y1 - ny + ey, -k, k, x1 + nx + ex, y1 + ny + ey, k, k, color, color);
    }

    /** An unsmoothed rectangle with a vertical gradient. */
    public void solid(float x0, float y0, float x1, float y1, int topColor, int bottomColor) {
        if (x1 <= x0 || y1 <= y0) return;
        quad(x0, y0, 0, 0, x0, y1, 0, 0, x1, y1, 0, 0, x1, y0, 0, 0, topColor, bottomColor);
    }

    /** Vertices a, b, c, d in order; a and d take the first color, b and c the second. */
    private void quad(float ax, float ay, float au, float av, float bx, float by, float bu, float bv,
                      float cx, float cy, float cu, float cv, float dx, float dy, float du, float dv,
                      int adColor, int bcColor) {
        // Twice the signed area. GUI quads are wound so that this is negative (y points
        // down); the other winding would be culled.
        float area = (ax * by - bx * ay) + (bx * cy - cx * by) + (cx * dy - dx * cy) + (dx * ay - ax * dy);
        if (area == 0f) return;
        vertex(ax, ay, au, av, adColor);
        if (area < 0f) {
            vertex(bx, by, bu, bv, bcColor);
            vertex(cx, cy, cu, cv, bcColor);
            vertex(dx, dy, du, dv, adColor);
        } else {
            vertex(dx, dy, du, dv, adColor);
            vertex(cx, cy, cu, cv, bcColor);
            vertex(bx, by, bu, bv, bcColor);
        }
    }

    private void vertex(float x, float y, float u, float v, int color) {
        if (vertices == colors.length) {
            colors = Arrays.copyOf(colors, vertices * 2);
            data = Arrays.copyOf(data, vertices * 2 * FLOATS_PER_VERTEX);
        }
        int o = vertices * FLOATS_PER_VERTEX;
        data[o] = x;
        data[o + 1] = y;
        data[o + 2] = u;
        data[o + 3] = v;
        colors[vertices++] = color;
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
    }
}
