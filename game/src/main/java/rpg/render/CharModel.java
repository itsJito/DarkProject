package rpg.render;

import java.util.Arrays;
import rpg.actor.Body;
import rpg.render.Skin.Part;

/**
 * A human figure's geometry, built from its skin: each body segment is the part's box with every face carrying the
 * skin's texels (merged into as few quads as the colours allow), in the segment's own pixel space with its joint at the
 * origin. Limbs are cut at the elbow and knee so they bend; the lower half laps half a pixel into the upper so a bent
 * joint shows no gap. The outer layer (armor) is the same, puffed out a little, as its own mesh.
 */
public final class CharModel {
    public enum Seg { HEAD, TORSO, R_ARM_UP, R_ARM_LO, L_ARM_UP, L_ARM_LO, R_LEG_UP, R_LEG_LO, L_LEG_UP, L_LEG_LO }
    public static final int SEGS = Seg.values().length;

    /** Vertices (10 floats each: position, colour, normal) per segment, base and outer layer. */
    public final float[][] base = new float[SEGS][], outer = new float[SEGS][];

    /** Adam: the torn ends, only for whoever lost something: what's left on him and what's on the floor, two layers each, by the limb's upper segment. */
    public final float[][][] torn = new float[4][SEGS][];
    void tear(Skin s, Seg up, boolean burnt) {
        float[][] a = Stump.build(s, up, false, burnt), b = Stump.build(s, up, true, burnt);
        torn[0][up.ordinal()] = a[0]; torn[1][up.ordinal()] = a[1]; torn[2][up.ordinal()] = b[0]; torn[3][up.ordinal()] = b[1];
    }

    public static CharModel build(Skin s) {
        CharModel m = new CharModel();
        Body b = s.body;
        int[] h = b.head, t = b.torso, a = b.arm, l = b.leg;
        m.head(s, h);
        // the silhouette fills out or draws in the torso and limbs (the same texels stretch over them)
        float tx = t[0] * b.girth / 2f, tz = t[2] * b.depth / 2f;
        if (b.bust <= 0) m.seg(Seg.TORSO, s, Part.TORSO, Part.JACKET, 0.25f, -tx, 0, -tz, tx, t[1], tz, 0, true, true, 0, 0);
        else m.feminine(s, b, tx, tz, t[1]);
        // arms: the shoulder pivot two pixels below the arm's top; cut at the elbow
        float ax = a[0] * b.limb / 2f, az = a[2] * b.limb / 2f;
        for (boolean right : new boolean[]{true, false}) {
            Part p = right ? Part.R_ARM : Part.L_ARM, o = right ? Part.R_SLEEVE : Part.L_SLEEVE;
            float cut = Body.ARM_CUT, top = Body.ARM_TOP, end = Body.ARM_END;
            m.seg(right ? Seg.R_ARM_UP : Seg.L_ARM_UP, s, p, o, 0.25f, -ax, cut, -az, ax, top, az, 0, true, false, 0, (top - cut));
            m.seg(right ? Seg.R_ARM_LO : Seg.L_ARM_LO, s, p, o, 0.25f, -ax, end - cut, -az, ax, 0.5f, az, (top - cut - 0.5f) * Skin.T, false, true, 0.5f, 0);
        }
        // legs: hanging from the hip; cut at the knee
        // Leave a seam between the trouser shells, including the extra quarter pixel of cloth.
        float lx = l[0] * b.limb / 2f - 0.13f, lz = l[2] * b.limb / 2f;
        for (boolean right : new boolean[]{true, false}) {
            Part p = right ? Part.R_LEG : Part.L_LEG, o = right ? Part.R_PANTS : Part.L_PANTS;
            m.seg(right ? Seg.R_LEG_UP : Seg.L_LEG_UP, s, p, o, 0.25f, -lx, -Body.THIGH, -lz, lx, 0, lz, 0, true, false, 0, Body.THIGH);
            m.seg(right ? Seg.R_LEG_LO : Seg.L_LEG_LO, s, p, o, 0.25f, -lx, -Body.SHIN, -lz, lx, 0.5f, lz, (Body.THIGH - 0.5f) * Skin.T, false, true, 0.5f, 0);
        }
        for (Seg shin : new Seg[]{Seg.L_LEG_LO, Seg.R_LEG_LO}) {
            for (float[] layer : new float[][]{m.base[shin.ordinal()], m.outer[shin.ordinal()]})
                for (int i = 0; i < layer.length; i += 10) {
                    float taper = Math.clamp(-layer[i + 1] / Body.SHIN, 0, 1);
                    layer[i] *= 1 - 0.10f * taper;
                    layer[i + 2] *= 1 - 0.08f * taper;
                }
        }
        new ApparelMesh(m, s).fit();
        return m;
    }

    /**
     * A woman's torso: the chest, a drawn-in waist and flared hips stacked on the same skeleton (each showing its own
     * rows of the torso's texels, so the clothes run on unbroken), and the bust standing forward of the chest in two
     * steps so it reads rounded rather than as a shelf. The ledges where the waist draws in are closed in the colour of
     * the cloth beside them. The outer layer (armor, loose cloth) follows the same shape, puffed.
     */
    private void feminine(Skin s, Body b, float tx, float tz, float h) {
        float wy = 4, cy = 7;                                    // the hips run to 4 px up, the waist to 7, the chest to the top
        float ww = tx - b.waist * 0.5f, hw = tx + b.hips * 0.45f, wz = tz - b.waist * 0.25f, hz = tz + b.hips * 0.3f;
        float by0 = cy + 0.8f, by1 = cy + 2.6f, by2 = cy + 3.5f, bx = tx - 0.55f;
        java.util.List<float[]> in = new java.util.ArrayList<>(), out = new java.util.ArrayList<>();
        for (int layer = 0; layer < 2; layer++) {
            Part p = layer == 0 ? Part.TORSO : Part.JACKET;
            float u = layer == 0 ? 0 : 0.25f;
            java.util.List<float[]> to = layer == 0 ? in : out;
            to.add(box(s, p, u, -tx - u, cy, -tz - u, tx + u, h + u, tz + u, 0, true, false, 0, 1));                                 // chest
            to.add(box(s, p, u, -ww - u, wy, -wz - u, ww + u, cy, wz + u, Math.round((h - cy) * Skin.T), false, false, 0, 0));        // waist
            to.add(box(s, p, u, -hw - u, -u, -hz - u, hw + u, wy, hz + u, Math.round((h - wy) * Skin.T), false, true, 1, 0));          // hips
            to.add(box(s, p, u, -bx - u, by0, -tz - b.bust - u, bx + u, by1, -tz, Math.round((h - by1) * Skin.T), false, false, 1, 1)); // bust
            to.add(box(s, p, u, -bx + 0.2f - u, by1, -tz - b.bust * 0.55f - u, bx - 0.2f + u, by2, -tz, Math.round((h - by2) * Skin.T), false, false, 1, 0));
        }
        // Meet both adjacent bands at the waist so the shell has no open horizontal ledges.
        for (var pieces : java.util.List.of(in, out)) {
            float u = pieces == out ? 0.25f : 0;
            float[] mid = pieces.get(1);
            for (int i = 0; i < mid.length; i += 10) {
                float t = (mid[i + 1] - wy) / (cy - wy);
                float lower = Math.max(0, 1 - 2 * t), upper = Math.max(0, 2 * t - 1);
                mid[i] *= 1 + ((hw - ww) * lower + (tx - ww) * upper) / (ww + u);
                mid[i + 2] *= 1 + ((hz - wz) * lower + (tz - wz) * upper) / (wz + u);
            }
        }
        base[Seg.TORSO.ordinal()] = concat(in);
        outer[Seg.TORSO.ordinal()] = concat(out);
    }

    /** Down to the cheekbones in one piece, then the jaw a painted row at a time. Two big triangles pulled the mouth crooked. */
    private void head(Skin s, int[] h) {
        float x = h[0] / 2f, z = h[2] / 2f, row = 1f / Skin.T; int jaw = 5;
        for (int layer = 0; layer < 2; layer++) {
            Part p = layer == 0 ? Part.HEAD : Part.HAT; float u = layer * .5f; var l = new java.util.ArrayList<float[]>();
            l.add(box(s, p, u, -x - u, jaw * row, -z - u, x + u, h[1] + u, z + u, 0, true, false, 0, 0));
            for (int i = 0; i < jaw; i++) l.add(box(s, p, u, -x - u, i == 0 ? -u : i * row, -z - u, x + u, (i + 1) * row, z + u, h[1] * Skin.T - 1 - i, false, i == 0, 0, 0));
            float[] v = concat(l); for (int i = 0; i < v.length; i += 10) v[i] *= s.shape.in(v[i + 1] / h[1] - .5f);
            (layer == 0 ? base : outer)[Seg.HEAD.ordinal()] = v;
        }
    }

    private static float[] concat(java.util.List<float[]> parts) {
        int n = 0;
        for (float[] f : parts) n += f.length;
        float[] r = new float[n];
        int at = 0;
        for (float[] f : parts) { System.arraycopy(f, 0, r, at, f.length); at += f.length; }
        return r;
    }

    /**
     * One segment: the box x0..x1, y0..y1, z0..z1 (pixels) showing rows from rowOffset of the part's side faces; with its
     * top and/or bottom face; a lapped top (lap pixels) has no top face; a cut bottom (cutDepth) is closed in one colour.
     */
    private void seg(Seg seg, Skin s, Part p, Part over, float puff, float x0, float y0, float z0, float x1, float y1, float z1,
                     float rowOffset, boolean topFace, boolean bottomFace, float lap, float cutDepth) {
        base[seg.ordinal()] = box(s, p, 0, x0, y0, z0, x1, y1, z1, (int) rowOffset, topFace, bottomFace, lap, cutDepth);
        // Recess the underlying joint beneath the overlapping armor cuff. Straight box corners otherwise
        // emerge through the neighboring plate when the elbow or knee folds.
        if(!topFace || !bottomFace) {
            float[] vertices=base[seg.ordinal()];
            for(int i=0;i<vertices.length;i+=10) {
                float distance=!bottomFace?vertices[i+1]-y0:y1-vertices[i+1];
                float inset=1-0.18f*Math.clamp(1-distance/0.9f,0,1);
                vertices[i]*=inset;vertices[i+2]*=inset;
            }
        }
        float py0 = bottomFace ? y0 - puff : y0, py1 = topFace ? y1 + puff : y1;
        outer[seg.ordinal()] = box(s, over, puff, x0 - puff, py0, z0 - puff, x1 + puff, py1, z1 + puff, (int) rowOffset, topFace, bottomFace, lap, cutDepth);
        // the outer layer rounds in toward a bending joint as
        // well: the plate's square corners met edge to edge when the limb folded and stood out through each other. The
        // lower piece (it laps into the upper) draws in more, sliding under the upper's rim like a couter or a poleyn.
        if (!topFace || !bottomFace) {
            float[] vertices = outer[seg.ordinal()];
            boolean lower = !topFace;
            float span = lower ? 1.4f : 1.1f, depth = lower ? 0.24f : 0.12f;
            for (int i = 0; i < vertices.length; i += 10) {
                float distance = !bottomFace ? vertices[i + 1] - py0 : py1 - vertices[i + 1];
                float inset = 1 - depth * Math.clamp(1 - distance / span, 0, 1);
                vertices[i] *= inset; vertices[i + 2] *= inset;
            }
        }
    }

    private static float[] box(Skin s, Part p, float puff, float x0, float y0, float z0, float x1, float y1, float z1, int rowOffset,
                               boolean topFace, boolean bottomFace, float lap, float cutDepth) {
        Quads q = new Quads();
        // the rows of the side faces this segment shows (puffed ends add no rows: the texels stretch over them)
        int[] fr = s.face(p, Skin.FRONT);
        int rows = Math.min(fr[3] - rowOffset, Math.round((y1 - y0 - (topFace ? puff : 0) - (bottomFace ? puff : 0)) * Skin.T));
        // front (-z), back (+z), right (+x), left (-x): top-left corner, top-right, bottom-left, normal
        face(q, s, p, Skin.FRONT, rowOffset, rows, new float[]{x1, y1, z0}, new float[]{x0, y1, z0}, new float[]{x1, y0, z0}, 0, 0, -1);
        face(q, s, p, Skin.BACK, rowOffset, rows, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, new float[]{x0, y0, z1}, 0, 0, 1);
        face(q, s, p, Skin.RIGHT, rowOffset, rows, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, new float[]{x1, y0, z1}, 1, 0, 0);
        face(q, s, p, Skin.LEFT, rowOffset, rows, new float[]{x0, y1, z0}, new float[]{x0, y1, z1}, new float[]{x0, y0, z0}, -1, 0, 0);
        int[] tf = s.face(p, Skin.TOP);
        if (topFace) face(q, s, p, Skin.TOP, 0, tf[3], new float[]{x1, y1, z1}, new float[]{x0, y1, z1}, new float[]{x1, y1, z0}, 0, 1, 0);
        if (bottomFace) face(q, s, p, Skin.BOTTOM, 0, tf[3], new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, new float[]{x1, y0, z1}, 0, -1, 0);
        // a cut end: closed in the colour of the side texels beside it (seen only when the joint bends)
        if (!bottomFace && cutDepth > 0 && rows > 0) {
            int col = s.get(p, Skin.FRONT, fr[2] / 2, rowOffset + rows - 1);
            if ((col >>> 24) != 0) q.quad(new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, new float[]{x1, y0, z1}, col, 0, -1, 0);
        }
        if (!topFace && lap > 0) {
            int col = s.get(p, Skin.FRONT, fr[2] / 2, rowOffset);
            if ((col >>> 24) != 0) q.quad(new float[]{x1, y1, z1}, new float[]{x0, y1, z1}, new float[]{x1, y1, z0}, col, 0, 1, 0);
        }
        return q.array();
    }

    /** One face: its texels from the skin (rows from rowOffset), merged greedily into rectangles of one colour. */
    private static void face(Quads q, Skin s, Part p, int f, int rowOffset, int rows, float[] tl, float[] tr, float[] bl, float nx, float ny, float nz) {
        int[] r = s.face(p, f);
        int cols = r[2];
        if (cols <= 0 || rows <= 0) return;
        // Adam: a face with a wound on it is built from cells six times finer. A bullet hole in 28 mm texels is a red brick
        Wounds.Fine hurt = s.fine(p, f);
        int k0 = hurt == null ? 1 : Wounds.FINE;
        cols *= k0; rows *= k0; rowOffset *= k0;
        int[] grid = new int[cols * rows];float[] depth=new float[grid.length], wet = new float[grid.length];
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            if (hurt == null) { grid[j * cols + i] = s.get(p, f, i, rowOffset + j); continue; }
            int at = (rowOffset + j) * cols + i;
            if (at >= hurt.px().length) continue;
            grid[j * cols + i] = hurt.px()[at]; depth[j * cols + i] = hurt.deep()[at]; wet[j * cols + i] = hurt.wet()[at];
        }
        float[] u = {(tr[0] - tl[0]) / cols, (tr[1] - tl[1]) / cols, (tr[2] - tl[2]) / cols};
        float[] v = {(bl[0] - tl[0]) / rows, (bl[1] - tl[1]) / rows, (bl[2] - tl[2]) / rows};
        boolean[] used = new boolean[grid.length];
        for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
            int k = j * cols + i, col = grid[k];
            if (used[k] || (col >>> 24) == 0) continue;
            int w = 1;
            while (i + w < cols && !used[k + w] && grid[k + w] == col && depth[k+w]==depth[k] && wet[k + w] == wet[k]) w++;
            int h = 1;
            grow:
            while (j + h < rows) {
                for (int x = 0; x < w; x++) { int kk = (j + h) * cols + i + x; if (used[kk] || grid[kk] != col || depth[kk]!=depth[k] || wet[kk] != wet[k]) break grow; }
                h++;
            }
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) used[(j + y) * cols + i + x] = true;
            float[] a = {tl[0] + u[0] * i + v[0] * j-nx*depth[k], tl[1] + u[1] * i + v[1] * j-ny*depth[k], tl[2] + u[2] * i + v[2] * j-nz*depth[k]};
            float[] b = {a[0] + u[0] * w, a[1] + u[1] * w, a[2] + u[2] * w};
            float[] d = {a[0] + v[0] * h, a[1] + v[1] * h, a[2] + v[2] * h};
            q.quad(a, b, d, col, nx, ny, nz, wet[k]);
        }
        if (hurt == null) return;
        // Connect the recessed texels to their neighbors: actual stepped voxel grooves with closed walls.
        float ul=(float)Math.sqrt(u[0]*u[0]+u[1]*u[1]+u[2]*u[2]),vl=(float)Math.sqrt(v[0]*v[0]+v[1]*v[1]+v[2]*v[2]);
        for(int j=0;j<rows;j++)for(int i=0;i<cols;i++) {
            int cell=j*cols+i;if((grid[cell]>>>24)==0)continue;
            for(int side=0;side<4;side++) {
                int ni=i+(side==0?-1:side==1?1:0),nj=j+(side==2?-1:side==3?1:0);
                float neighbor=ni<0 || ni>=cols || nj<0 || nj>=rows?0:depth[nj*cols+ni];
                if(neighbor>=depth[cell])continue;
                float x=i+(side==1?1:0),y=j+(side==3?1:0);
                float[] a=surface(tl,u,v,x,y,nx,ny,nz,neighbor);
                float[] b=surface(tl,u,v,x+(side>=2?1:0),y+(side<2?1:0),nx,ny,nz,neighbor);
                float[] d=surface(tl,u,v,x,y,nx,ny,nz,depth[cell]);
                float sign=side==0 || side==2?1:-1;
                float[] tangent=side<2?u:v;float length=side<2?ul:vl;
                q.quad(a,b,d,Skin.shade(grid[cell],.8f),tangent[0]/length*sign,tangent[1]/length*sign,tangent[2]/length*sign,wet[cell]);
            }
        }
    }
    private static float[] surface(float[] origin,float[] u,float[] v,float x,float y,float nx,float ny,float nz,float depth) {
        return new float[]{origin[0]+u[0]*x+v[0]*y-nx*depth,origin[1]+u[1]*x+v[1]*y-ny*depth,origin[2]+u[2]*x+v[2]*y-nz*depth};
    }

    /** A growing vertex list. */
    static final class Quads {
        float[] v = new float[60 * 64];
        int n;

        /** The parallelogram a, b, d (and b + d - a), wound to face its normal. */
        void quad(float[] a, float[] b, float[] d, int argb, float nx, float ny, float nz) { quad(a, b, d, argb, nx, ny, nz, 0); }
        /** wet: 0 dry to 1 dripping. It rides on top of the alpha, model_gbuffer.frag turns it into shine. */
        void quad(float[] a, float[] b, float[] d, int argb, float nx, float ny, float nz, float wet) {
            float[] c = {b[0] + d[0] - a[0], b[1] + d[1] - a[1], b[2] + d[2] - a[2]};
            float e1x = b[0] - a[0], e1y = b[1] - a[1], e1z = b[2] - a[2], e2x = c[0] - a[0], e2y = c[1] - a[1], e2z = c[2] - a[2];
            float dot = (e1y * e2z - e1z * e2y) * nx + (e1z * e2x - e1x * e2z) * ny + (e1x * e2y - e1y * e2x) * nz;
            float[][] tri = dot >= 0 ? new float[][]{a, b, c, a, c, d} : new float[][]{a, c, b, a, d, c};
            if (n + 60 > v.length) v = Arrays.copyOf(v, v.length * 2);
            float r = ((argb >> 16) & 255) / 255f, g = ((argb >> 8) & 255) / 255f, bl = (argb & 255) / 255f;
            for (float[] p : tri) { v[n++] = p[0]; v[n++] = p[1]; v[n++] = p[2]; v[n++] = r; v[n++] = g; v[n++] = bl; v[n++] = 1 + wet; v[n++] = nx; v[n++] = ny; v[n++] = nz; }
        }

        float[] array() { return Arrays.copyOf(v, n); }
    }
}
