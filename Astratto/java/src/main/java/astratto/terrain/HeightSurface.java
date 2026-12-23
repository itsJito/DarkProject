package astratto.terrain;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.BitSet;

/**
 * A metric height-derived triangular surface, including negative coordinates and heights.
 * A cell's diagonal is shared by player contact, navigation and the finest rendered mesh.
 * Elevations are centimetres above a caller-supplied datum. X grows east, Z grows south.
 */
public final class HeightSurface {
    public final int width, depth;
    public final float x0, z0, datum;
    private final int stride;
    private final char[] cm;

    public HeightSurface(int width, int depth, float x0, float z0, float datum, char[] centimetres) {
        if (width < 1 || depth < 1 || (width + 1L) * (depth + 1L) != centimetres.length)
            throw new IllegalArgumentException("incomplete elevation array");
        this.width = width;
        this.depth = depth;
        this.x0 = x0;
        this.z0 = z0;
        this.datum = datum;
        this.stride = width + 1;
        this.cm = centimetres;
    }

    public boolean contains(float x, float z) {
        return x >= x0 && x <= x0 + width && z >= z0 && z <= z0 + depth;
    }

    public float vertex(int i, int j) { return datum + cm[j * stride + i] * .01f; }

    public float height(float x, float z) {
        if (!contains(x, z)) return Float.NaN;
        float a = x - x0, b = z - z0;
        int i = Math.min((int) a, width - 1), j = Math.min((int) b, depth - 1);
        float u = a - i, v = b - j;
        int p = j * stride + i;
        float h00 = cm[p], h10 = cm[p+1], h01 = cm[p+stride], h11 = cm[p+stride+1];
        float h;
        if (((i ^ j) & 1) == 0)
            h = u >= v ? h00 + u*(h10-h00) + v*(h11-h10) : h00 + v*(h01-h00) + u*(h11-h01);
        else
            h = u + v <= 1 ? h00 + u*(h10-h00) + v*(h01-h00) : h11 + (1-u)*(h01-h11) + (1-v)*(h10-h11);
        return datum + h * .01f;
    }

    /** Progressive longest-edge bisection. A midpoint is shared by both triangles of its
     * diamond. Propagating the split to both parents prevents internal T junctions.
     * Perimeter vertices remain locked even between unrelated detail levels. */
    public final class Tessellator {
        private final int size, pitch;
        private final boolean[] split;
        private final int[] remap;
        private final BitSet fixed = new BitSet();
        private int ox, oz;
        private FloatBuffer vertices;
        private IntBuffer indices;

        public Tessellator(int size) {
            if (size < 2 || size > 1024 || Integer.bitCount(size) != 1 || width % size != 0 || depth % size != 0)
                throw new IllegalArgumentException("tile must divide the grid and be a power of two");
            this.size = size;
            pitch = size+1;
            split = new boolean[pitch*pitch];
            remap = new int[pitch*pitch];
        }

        /** Lock a surveyed or otherwise sensitive part of the surface at full resolution. */
        public void retain(int x, int z) {
            if (x >= 0 && x <= width && z >= 0 && z <= depth) fixed.set(z*stride+x);
        }

        /** Evaluate one whole patch. Buffers must hold (size+1)^2 vertices of ten floats, 6*size^2 indices. */
        public void mesh(int x, int z, float errorMeters, FloatBuffer verts, IntBuffer ib) {
            if (x < 0 || z < 0 || x+size > width || z+size > depth || x%size != 0 || z%size != 0)
                throw new IllegalArgumentException("misaligned tile");
            ox = x; oz = z;
            vertices = verts.clear();
            indices = ib.clear();
            Arrays.fill(remap,-1);
            Arrays.fill(split,errorMeters <= 0);
            if (errorMeters > 0) {
                int tolerance = Math.round(errorMeters * 200);
                for (int step = 1; step < size; step *= 2) {
                    // Coarse cell edge midpoints, then its diagonal. Always retain
                    // enough samples for a bounded lighting footprint in flat areas.
                    for (int b = 0; b <= size; b += step) {
                        boolean rowEven = (b & step) == 0;
                        for (int a = rowEven ? step : 0; a <= size; a += step*2) {
                            int p = b*pitch+a, ix = (b+oz)*stride+a+ox;
                            int offset = rowEven ? step : step*stride;
                            if (a == 0 || b == 0 || a == size || b == size || split[p] || step >= 16 || fixed.get(ix) ||
                                    Math.abs(cm[ix]*2 - cm[ix-offset] - cm[ix+offset]) > tolerance) {
                                split[p] = true;
                                if (rowEven) {
                                    if (b > 0) split[p-pitch*step] = true;
                                    if (b < size) split[p+pitch*step] = true;
                                } else {
                                    if (a > 0) split[p-step] = true;
                                    if (a < size) split[p+step] = true;
                                }
                            }
                        }
                    }
                    for (int b = step; b < size; b += step*2) for (int a = step; a < size; a += step*2) {
                        int p = b*pitch+a, ix = (b+oz)*stride+a+ox;
                        int diag = ((a^b) & (step*2)) == 0 ? 1 : -1;
                        int offset = (stride+diag)*step;
                        if (split[p] || fixed.get(ix) || Math.abs(cm[ix]*2 - cm[ix-offset] - cm[ix+offset]) > tolerance) {
                            split[p] = true;
                            int next = (pitch-diag)*step;
                            split[p-next] = split[p+next] = true;
                        }
                    }
                }
            }
            int end = pitch*pitch-1;
            emit(0,end,size);
            emit(end,0,size*pitch);
            verts.flip();
            ib.flip();
        }

        private void emit(int a,int b,int c) {
            int mid = (a+b) >>> 1;
            if (split[mid] && (Math.abs(a%pitch-b%pitch) > 1 || Math.abs(a/pitch-b/pitch) > 1)) {
                emit(c,a,mid);
                emit(b,c,mid);
            } else {
                indices.put(index(a)).put(index(b)).put(index(c));
            }
        }

        private int index(int p) {
            int id = remap[p];
            if (id >= 0) return id;
            int x = ox+p%pitch, z = oz+p/pitch;
            int step = z*stride+x;
            float dx = (cm[step-(x>0 ? 1 : 0)]-cm[step+(x<width ? 1 : 0)])*.005f;
            float dz = (cm[step-(z>0 ? stride : 0)]-cm[step+(z<depth ? stride : 0)])*.005f;
            float scale = 1f/(float)Math.sqrt(1+dx*dx+dz*dz);
            id = remap[p] = vertices.position()/10;
            vertices.put(x0+x).put(vertex(x,z)).put(z0+z);
            vertices.put(dx*scale).put(scale).put(dz*scale);
            vertices.put(0).put(0).put(0).put(0);
            return id;
        }
    }
}
