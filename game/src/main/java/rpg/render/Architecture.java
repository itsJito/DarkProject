package rpg.render;

import dark.world.BuildingFace;
import rpg.world.Blocks;
import dark.world.DevCity;

/** Relief meshes are batched per elevation. The shell remains authoritative for all openings. */
final class Architecture {
    private Architecture() {}

    private static int cell(byte[] layout, int x, int y, int z) {
        return layout[(x * DevCity.S + z) * DevCity.H + y] & 255;
    }

    static Props.Layer[] build(BuildingFace f) {
        // Frames survive broken panes and doors opening, even when first seen after a reload.
        byte[] layout = DevCity.cells();
        Meshes.Boxes stone = new Meshes.Boxes(), metal = new Meshes.Boxes(), cloth = new Meshes.Boxes();
        boolean clay = f.wall() == Blocks.BRICK, civic = f.wall() == Blocks.CONCRETE;
        boolean cafe = f.wall() == Blocks.STONE_BRICKS, clinic = f.wall() == Blocks.WHITE_ASHLAR;
        boolean industrial = f.wall() == Blocks.IRON_BLOCK;
        int trim = clay ? 0xC9AD8B : cafe ? 0xD5C6AA : civic ? 0xABB7B7 : 0xE0D9C4;
        int enamel = clinic ? 0x356E68 : civic ? 0x324D69 : cafe ? 0x773737 :
                industrial ? 0x566365 : clay ? 0x3B5753 : 0x895437;
        int frame = clay ? 0x423B35 : 0x33464A;
        float w = f.width(), top = f.floors() * f.height() + 2;
        // Stepped coping, with a shadow line and a continuous painted metal drip edge.
        stone.rgb(0, top - 0.24f, -0.075f, w + 0.15f, 0.24f, 0.17f, trim);
        metal.rgb(0, top - 0.43f, -0.069f, w + 0.12f, 0.12f, 0.15f, enamel);
        stone.rgb(0, top - 0.055f, -0.14f, w + 0.34f, 0.14f, 0.32f, trim);
        for (int floor = 0; floor < f.floors(); floor++) {
            float base = floor * f.height();
            boolean shop = f.retail() && floor == 0;
            if (floor > 0) {
                stone.rgb(0, base + 0.17f, -0.09f, w + 0.18f, 0.19f, 0.22f, trim);
                metal.rgb(0, base + 0.32f, -0.055f, w + 0.10f, 0.09f, 0.13f, enamel);
            }
            for (int i = 0; i < f.width(); i++) {
                int x = f.x() + f.dx() * i, z = f.z() + f.dz() * i;
                int y = f.ground() + floor * f.height();
                float u = i - (w - 1) * 0.5f;
                int cell = cell(layout, x, y + 1, z);
                if (cell == f.wall() && (i == 0 || i == f.width() - 1)) {
                    // Corner pilasters with projecting bases and capitals.
                    float axis = u + Math.signum(u) * 0.1f;
                    stone.rgb(axis, base + 2, -0.055f, 0.70f, 3.98f, 0.125f, trim);
                    stone.rgb(axis, base + 0.37f, -0.12f, 0.83f, 0.69f, 0.25f, enamel);
                    stone.rgb(axis, base + 3.78f, -0.11f, 0.85f, 0.27f, 0.24f, trim);
                    metal.rgb(axis, base + 2.14f, -0.13f, 0.086f, 2.86f, 0.04f, enamel);
                }
                if (floor == 0 && cell(layout, x, y, z) == f.wall()) {
                    stone.rgb(u, 0.17f, -0.042f, 1, 0.34f, 0.095f, frame);
                    stone.rgb(u, 0.37f, -0.055f, 1, 0.072f, 0.126f, trim);
                }
                if (floor == 0 && cell == Blocks.AIR && cell(layout, x, y, z) == Blocks.AIR) {
                    // Recessed portal, with jambs on the masonry side of each opening.
                    float depth = civic || clinic ? 0.89f : 0.51f;
                    metal.rgb(u, 2.39f, -depth / 2, 1, 0.12f, depth, enamel);
                    stone.rgb(u, 2.48f, -depth / 2, 1, 0.08f, depth + 0.04f, trim);
                    for (int side : new int[]{-1, 1}) {
                        if (cell(layout, x + side * f.dx(), y, z + side * f.dz()) == Blocks.AIR) continue;
                        float post = u + side * 0.59f;
                        stone.rgb(post, 1.16f, -0.082f, 0.18f, 2.32f, 0.17f, trim);
                        metal.rgb(post, 1.16f, -0.18f, 0.084f, 2.32f, 0.049f, enamel);
                        metal.rgb(post, 2.39f, -depth / 2, 0.22f, 0.12f, depth, enamel);
                        stone.rgb(post, 2.48f, -depth / 2, 0.22f, 0.08f, depth + 0.04f, trim);
                    }
                }
                if (!Blocks.glass(cell) || !Blocks.glass(cell(layout, x, y + 2, z))) continue;
                float sill = shop ? 0.04f : 0.98f;
                for (int side : new int[]{-1,1}) {
                    if (shop && side < 0 && Blocks.glass(cell(layout, x - f.dx(), y + 1, z - f.dz()))) continue;
                    metal.rgb(u + side * 0.5f, base + (3 + sill) / 2, -0.04f,
                            shop ? 0.061f : 0.088f, 3 - sill, 0.094f, frame);
                }
                metal.rgb(u, base + 2, -0.035f, 1, 0.052f, 0.08f, frame);
                stone.rgb(u, base + sill, -0.088f, shop ? 1 : 1.32f, 0.108f, 0.19f, trim);
                if (shop) {
                    metal.rgb(u, 3.04f, -0.17f, 1, 0.16f, 0.36f, enamel);
                    continue;
                }
                stone.rgb(u, base + 3.08f, -0.069f, 1.27f, 0.16f, 0.155f, trim);
                int bay = Math.floorMod(i / 2 + f.x() + f.z(), 3);
                if (clay && floor > 0 && bay == 1) {
                    // Shallow iron Juliette balconies with a solid slab and a separate rail.
                    stone.rgb(u, base + 0.86f, -0.22f, 1.61f, 0.16f, 0.46f, trim);
                    metal.rgb(u, base + 1.63f, -0.404f, 1.51f, 0.058f, 0.065f, frame);
                    for (int bar = -4; bar <= 4; bar++)
                        metal.rgb(u + bar * 0.18f, base + 1.27f, -0.397f, 0.034f, 0.70f, 0.034f, frame);
                    for (int side : new int[]{-1,1})
                        metal.rgb(u + side * 0.72f, base + 1.63f, -0.21f, 0.056f, 0.058f, 0.38f, frame);
                } else if (cafe && floor == 0 && Math.abs(u) > 3.4f) {
                    for (int stripe = -2; stripe <= 2; stripe++) {
                        int tone = stripe % 2 == 0 ? enamel : 0xEAD4AC;
                        for (int step = 0; step < 4; step++)
                            cloth.rgb(u + stripe * 0.30f, 3.08f - step * 0.09f, -0.085f - step * 0.16f,
                                    0.30f, 0.106f, 0.17f, tone);
                        cloth.rgb(u + stripe * 0.30f, 2.69f, -0.625f, 0.30f, 0.17f, 0.04f, tone);
                    }
                } else if (clinic || civic) {
                    metal.rgb(u, base + 0.72f, -0.037f, 1.04f, 0.34f, 0.08f, enamel);
                    metal.rgb(u, base + 3.18f, -0.14f, 1.38f, 0.064f, 0.30f, enamel);
                }
            }
        }
        return new Props.Layer[]{new Props.Layer(stone, 0.83f, 0, 0), new Props.Layer(metal, 0.41f, 0.29f, 0),
                new Props.Layer(cloth, 0.91f, 0, 0)};
    }
}
