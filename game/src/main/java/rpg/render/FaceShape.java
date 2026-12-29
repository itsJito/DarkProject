package rpg.render;

import rpg.actor.Appearance;

/**
 * The bones under a face, five for him and five for her. Hoodie: there was one, on everybody. Different hair, different
 * paint, same bloke. Now the outline bends at the cheek and the jaw, and whatever's drawn on top (brows, lids, lips,
 * ears, beard) asks this where to go. Head units: 1 x 1 x 1 round the middle, the face at z -.5.
 *
 * @param temple  how wide the head is at the top, then at the cheekbones, beside the mouth, and at the chin
 * @param set     eyes apart (+1) or close together (-1), in painted squares
 * @param eyes    0 plain, 1 half shut, 2 big
 * @param browUp  brows lower (+) or higher (-), in painted squares; browTall how thick; browTip the outer end up (+) or down (-)
 * @param noseW   nose width, noseY how much longer (+) or shorter (-) in painted squares, noseOut how far it sticks out
 * @param mouth   half its width in painted squares; full: how full the lips are, 0 to 2
 * @param chin    how wide the chin that stands out is, 0 for none
 */
public record FaceShape(String name, float temple, float cheek, float jowl, float jaw, int set, int eyes, int browUp, float browTall, int browTip,
                        float noseW, int noseY, float noseOut, int mouth, int full, float chin) {
    private static final FaceShape[] HIS = {
        //            name      temple cheek jowl  jaw    set eyes bUp bTall bTip noseW  nY  out    mouth full chin
        new FaceShape("Even",   1,     1,    .97f, .9f,   0,  0,   0,  1,    0,   1,     0,  1,     2,    1,   0),
        new FaceShape("Square", 1,     1.04f, 1.07f, 1.05f, 0, 1,  0,  1.7f, 0,   1.5f,  0,  1.1f,  3,    0,   .5f),
        new FaceShape("Lean",   .95f,  .88f, .8f,  .64f,  -1, 0,   -1, .7f,  -1,  .75f,  1,  1.6f,  2,    0,   .22f),
        new FaceShape("Round",  1,     1.08f, 1.07f, .86f, 1, 2,   -1, .9f,  0,   1.55f, -1, 1,     2,    2,   0),
        new FaceShape("Sharp",  1,     1,    .84f, .56f,  0,  1,   0,  1.3f, 1,   .95f,  1,  1.9f,  3,    1,   0)};
    private static final FaceShape[] HERS = {
        new FaceShape("Oval",   1,     .98f, .9f,  .72f,  0,  0,   0,  1,    0,   1,     0,  1,     2,    1,   0),
        new FaceShape("Heart",  1,     1,    .78f, .48f,  1,  2,   0,  .9f,  1,   .75f,  -1, .9f,   2,    2,   0),
        new FaceShape("Square", 1,     1.02f, 1.03f, .96f, 0, 1,   1,  1.7f, 0,   1.3f,  0,  1.1f,  3,    1,   .4f),
        new FaceShape("Round",  1,     1.07f, 1.05f, .84f, 0, 2,   0,  .7f,  -1,  1.5f,  -1, .9f,   2,    2,   0),
        new FaceShape("Long",   .95f,  .88f, .84f, .72f,  -1, 0,   0,  1,    0,   .85f,  1,  1.7f,  3,    0,   .2f)};

    public static FaceShape of(Appearance a) { return of(a.female, a.face); }
    public static FaceShape of(boolean female, int face) { return (female ? HERS : HIS)[Math.floorMod(face, Appearance.FACES)]; }

    /** Where the cheekbones are, just under the eyes. Nothing above this bends much, or the eyes go with it. */
    static final float BONE = -.1875f, LIPS = -.34f;
    /** How wide the head is at that height, -.5 the chin to .5 the crown. */
    public float in(float y) {
        if (y >= BONE) return cheek + (temple - cheek) * Math.min(1, (y - BONE) / (.5f - BONE));
        if (y >= LIPS) return jowl + (cheek - jowl) * (y - LIPS) / (BONE - LIPS);
        return jaw + (jowl - jaw) * Math.max(0, (y + .5f) / (LIPS + .5f));
    }
    /** Which way the eyes moved, in head units, for the one at x > 0. */
    public float eyeShift() { return set / 16f; }
    /** How much further down a big eye goes. */
    public float eyeDrop() { return eyes == 2 ? 1 / 16f : 0; }
    /** Anything built square gets pulled in to fit the head it's going on. */
    public Meshes.Boxes fit(Meshes.Boxes b) { for (float[] q : b.list) { float k = in(q[1]); q[0] *= k; q[3] *= k; } return b; }
    /** And the same for the bits laid over it while it moves. */
    public Faces.Bits fit(Faces.Bits to) { return (x, y, z, w, h, d, tip, rgb) -> { float k = in(y); to.bit(x * k, y, z, w * k, h, d, tip, rgb); }; }
}
