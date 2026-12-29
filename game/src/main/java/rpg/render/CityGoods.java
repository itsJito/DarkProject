package rpg.render;

import astratto.voxel.VoxModel;

/**
 * The city's counter goods at 1/64 m, each built to its real shape and size so that it reads at a glance in the hand, on
 * the ground and as its shop and inventory icon: a stacked burger, a plated diner meal, a deli sandwich half, a soda can, a
 * paper coffee cup, a crimped bag of chips, a bandage roll, a wrapped bouquet and a tin of pet food. Every model stands on
 * its base along +y, centred, with the base's middle as the point it is held and set down by.
 */
public final class CityGoods {
    private CityGoods() { }

    public static ItemModels.Model of(String id) {
        return switch (id) {
            case "cigarettes_sphynx" -> pack(0x174B70,0xE7BD65);
            case "cigarettes_wolfe" -> pack(0xAA303F,0xDDE4EC);
            case "cigarettes_gazelle" -> pack(0x18785D,0xEADFA3);
            case "donut" -> donut();
            case "burger" -> burger();
            case "meal" -> meal();
            case "sandwich" -> sandwich();
            case "soda" -> soda();
            case "coffee" -> coffee();
            case "chips" -> chips();
            case "bandage" -> bandage();
            case "flowers" -> flowers();
            case "pet_food" -> petFood();
            case "trash_bag" -> trashBag();
            default -> Cocktails.of(id);
        };
    }

    private static ItemModels.Model pack(int ink,int foil) {
        VoxModel m=new VoxModel(8,12,4);
        for(int x=0;x<8;x++) for(int y=0;y<12;y++) for(int z=0;z<4;z++) {
            int color=y==9 || y==1?foil:y>=8?0xF1E9D8:ink;
            if((z==0 || z==3) && Math.abs(x-3.5)+Math.abs(y-5)<2.5) color=foil;
            m.set(x,y,z,mat(color));
        }
        return new ItemModels.Model(m,4,0,2);
    }

    private static int mat(int rgb) { return ItemModels.mat(rgb); }
    private static int metal(int rgb) { return ItemModels.metal(rgb); }
    private static int sh(int c, float f) { return ItemModels.sh(c, f); }

    /** A filled round layer of radius r about the model's middle, a touch darker on the side away from the light. */
    private static void layer(VoxModel m, int c0, int y, float r, int col) {
        int lo = (int) Math.floor(-r - 1), hi = (int) Math.ceil(r + 1);
        for (int x = lo; x <= hi; x++) for (int z = lo; z <= hi; z++) {
            float dx = x, dz = z;
            if (dx * dx + dz * dz > r * r + 0.3f) continue;
            float side = (dx - dz) / Math.max(0.5f, r);
            put(m, c0 + x, y, c0 + z, side > 0.5f ? sh(col, 0.88f) : side < -0.5f ? sh(col, 1.07f) : col);
        }
    }
    /** A ring of radius r and thickness t about the model's middle. */
    private static void ring(VoxModel m, int c0, int y, float r, float t, int col) {
        int lo = (int) Math.floor(-r - 1), hi = (int) Math.ceil(r + 1);
        for (int x = lo; x <= hi; x++) for (int z = lo; z <= hi; z++) {
            float d = (float) Math.sqrt(x * x + z * z);
            if (d > r + 0.45f || d < r - t + 0.45f) continue;
            float side = (x - z) / Math.max(0.5f, r);
            put(m, c0 + x, y, c0 + z, side > 0.5f ? sh(col, 0.88f) : side < -0.5f ? sh(col, 1.07f) : col);
        }
    }
    private static void put(VoxModel m, int x, int y, int z, int c) {
        if (x < 0 || y < 0 || z < 0 || x >= m.sx || y >= m.sy || z >= m.sz) return;
        m.set(x, y, z, c);
    }
    private static ItemModels.Model done(VoxModel m) { return new ItemModels.Model(m, m.sx / 2f, 0, m.sz / 2f); }

    /** A raised ring with a pale fry line, strawberry glaze, uneven drips and short sugar strands. */
    static ItemModels.Model donut() {
        VoxModel m = new VoxModel(15,7,15);
        int[] dough={0xA85424,0xCD732C,0xF1B25E,0xDD893B,0xE89148};
        float[] outer={5.9f,6.75f,7.1f,7f,6.7f,5.95f};
        float[] inner={3.1f,2.35f,2.1f,2.1f,2.3f,3f};
        for (int x=-7;x<=7;x++) for (int z=-7;z<=7;z++) {
            double r=Math.hypot(x,z), a=Math.atan2(z,x);
            double wave=Math.sin(a*7)+0.55*Math.cos(a*11);
            for (int y=0;y<6;y++) {
                if (r>outer[y]+0.12*wave || r<inner[y]) continue;
                boolean icing=y>=4 || y==3 && wave>0 || y==2 && wave>1.17 && r>6;
                int rgb=icing ? y==5 ? 0xFF93B5 : y==4 ? 0xF76897 : 0xDA4876 : dough[y];
                put(m,7+x,y,7+z,sh(mat(rgb),1+(z-x)*0.012f));
            }
        }
        int[] sugar={0xFFF4D3,0x5ADFE8,0xFFDE54,0xFBF5FA,0xA44EC5,0xEA3055};
        int[][] strands={{-4,-3,1,0},{0,-5,0,1},{3,-4,1,0},{-5,0,0,1},{4,-1,1,0},
                {-3,3,0,1},{0,4,1,0},{3,3,1,0},{-2,-5,0,0},{5,1,0,0},{-3,-1,0,0},{2,5,0,0}};
        for(int i=0;i<strands.length;i++) {
            int[] q=strands[i]; int color=mat(sugar[i%sugar.length]);
            put(m,7+q[0],6,7+q[1],color);
            put(m,7+q[0]+q[2],6,7+q[1]+q[3],color);
        }
        return done(m);
    }

    /** A diner burger (12 cm across): bottom bun, a seared patty, melted cheese hanging over, lettuce, a sesame-topped dome. */
    static ItemModels.Model burger() {
        int w = 13, c = 6;
        VoxModel m = new VoxModel(w, 10, w);
        int bun = mat(0xC98A47), crumb = mat(0xE7C48C), patty = mat(0x5B3420), sear = mat(0x3E2216), cheese = mat(0xF2C230), lettuce = mat(0x5DAA3A), seed = mat(0xF4EBD2);
        layer(m, c, 0, 5.0f, sh(bun, 0.92f));
        layer(m, c, 1, 5.4f, crumb);
        layer(m, c, 2, 5.8f, patty); ring(m, c, 2, 5.8f, 1, sear);
        layer(m, c, 3, 5.6f, patty);
        // the cheese: a square slice laid over the round patty, its corners hanging past it
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) put(m, c + x, 4, c + z, cheese);
        for (int k : new int[]{-6, 6}) { put(m, c + k, 3, c + k, sh(cheese, 0.9f)); put(m, c - k, 3, c + k, sh(cheese, 0.9f)); }
        // lettuce, ruffled past the edge in places
        layer(m, c, 5, 5.6f, lettuce);
        for (int a = 0; a < 8; a++) { double t = a * Math.PI / 4 + 0.3; put(m, c + (int) Math.round(Math.cos(t) * 6.2), 5, c + (int) Math.round(Math.sin(t) * 6.2), sh(lettuce, 1.12f)); }
        // the top bun's dome
        layer(m, c, 6, 5.5f, crumb);
        layer(m, c, 7, 5.6f, bun);
        layer(m, c, 8, 4.8f, bun);
        layer(m, c, 9, 3.4f, sh(bun, 1.06f));
        int[][] seeds = {{-2, 9, 1}, {1, 9, -2}, {2, 9, 2}, {-3, 8, -3}, {4, 8, 0}, {0, 8, 4}, {-4, 8, 2}, {3, 8, -4}};
        for (int[] s : seeds) put(m, c + s[0], s[1], c + s[2], seed);
        return done(m);
    }

    /** A hot diner plate (22 cm): a white plate with a rim, a steak with grill lines, a mound of mash and green beans. */
    static ItemModels.Model meal() {
        int w = 15, c = 7;
        VoxModel m = new VoxModel(w, 6, w);
        int plate = mat(0xF1EFEA), rim = mat(0xD9D6CF), steak = mat(0x6A3A22), grill = mat(0x2E1A10), mash = mat(0xF3E2B0), bean = mat(0x4E9A3A), gravy = mat(0x7A4A22);
        layer(m, c, 0, 6.4f, sh(plate, 0.9f));
        layer(m, c, 1, 7.0f, plate);
        ring(m, c, 2, 7.0f, 1.2f, rim);
        // the steak, an oval to one side, grill lines across it
        for (int x = -5; x <= 1; x++) for (int z = -3; z <= 3; z++) {
            float ex = (x + 2) / 3.6f, ez = z / 3.2f;
            if (ex * ex + ez * ez > 1) continue;
            put(m, c + x, 2, c + z, steak);
            put(m, c + x, 3, c + z, (x + z) % 3 == 0 ? grill : sh(steak, 1.08f));
        }
        // mash with a pool of gravy
        for (int x = 2; x <= 5; x++) for (int z = -4; z <= 0; z++) { float dx = x - 3.5f, dz = z + 2f; if (dx * dx + dz * dz <= 4.2f) { put(m, c + x, 2, c + z, mash); put(m, c + x, 3, c + z, mash); } }
        put(m, c + 3, 4, c - 2, mash); put(m, c + 4, 4, c - 2, sh(mash, 0.94f)); put(m, c + 3, 4, c - 1, gravy); put(m, c + 4, 3, c - 3, gravy);
        // green beans laid side by side
        for (int b = 0; b < 4; b++) for (int x = 1; x <= 5; x++) put(m, c + x, 2, c + 2 + b, b % 2 == 0 ? bean : sh(bean, 1.12f));
        return done(m);
    }

    /** A deli sandwich half (cut on the diagonal): two slices with crust, lettuce, ham and cheese showing at the cut. */
    static ItemModels.Model sandwich() {
        int w = 12;
        VoxModel m = new VoxModel(w, 9, w);
        int crust = mat(0xB98448), bread = mat(0xEBD3A0), lettuce = mat(0x63B040), ham = mat(0xE38E8C), cheese = mat(0xF2C64A), tomato = mat(0xD8402E);
        int[] fill = {lettuce, tomato, ham, cheese};
        for (int y = 0; y < 9; y++) for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) {
            if (z > x) continue;                                   // the half: everything on one side of the cut
            boolean edge = x == w - 1 || z == 0;                   // the crust sides (the cut is the diagonal)
            boolean cut = x == z;
            int col;
            if (y <= 2 || y >= 6) col = edge ? crust : bread;
            else col = fill[y - 3];
            if (y == 8 && !edge) col = sh(bread, 1.05f);
            if (y == 8 && edge) col = sh(crust, 0.92f);
            if (cut && (y <= 2 || y >= 6)) col = sh(bread, 1.08f);
            put(m, x, y, z, col);
        }
        // the filling showing past the bread at the cut
        for (int x = 1; x < w - 1; x++) { put(m, x, 3, x + 1, lettuce); if (x % 3 == 0) put(m, x, 4, x + 1, tomato); }
        return new ItemModels.Model(m, w * 0.62f, 0, w * 0.38f);
    }

    /** A 330 ml soda can: silver base and top with a ring pull, a red body with a white wave band. */
    static ItemModels.Model soda() {
        int w = 7, c = 3, h = 12;
        VoxModel m = new VoxModel(w, h, w);
        int red = mat(0xC4232B), white = mat(0xF4F1EC), alu = metal(0xC6CBD2);
        for (int y = 0; y < h; y++) {
            float r = y == 0 || y == h - 1 ? 2.4f : 3.0f;
            int col = y <= 1 || y >= h - 2 ? alu : y == 5 || y == 6 ? white : red;
            layer(m, c, y, r, col);
            if (y >= 4 && y <= 7) { for (int a = 0; a < 6; a++) { double t = a * Math.PI / 3 + y * 0.4; put(m, c + (int) Math.round(Math.cos(t) * 3), y, c + (int) Math.round(Math.sin(t) * 3), (y + a) % 2 == 0 ? white : red); } }
        }
        ring(m, c, h - 1, 2.4f, 1, sh(alu, 1.1f));
        put(m, c, h - 1, c + 1, sh(alu, 0.7f)); put(m, c, h - 1, c, sh(alu, 0.8f));
        return done(m);
    }

    /** A paper coffee cup: white, tapering to its base, a brown card sleeve and a black snap lid with its sip hole. */
    static ItemModels.Model coffee() {
        int w = 9, c = 4, h = 12;
        VoxModel m = new VoxModel(w, h, w);
        int cup = mat(0xF4F2EE), sleeve = mat(0x9A6A3E), lid = mat(0x1E1F22);
        for (int y = 0; y < h - 2; y++) {
            float r = 2.7f + y * 0.14f;
            layer(m, c, y, r, y >= 3 && y <= 6 ? sleeve : y == 0 ? sh(cup, 0.9f) : cup);
        }
        layer(m, c, h - 2, 4.2f, lid);
        layer(m, c, h - 1, 3.4f, sh(lid, 1.25f));
        put(m, c + 2, h - 1, c, mat(0x050505));
        return done(m);
    }

    /** A bag of chips: a puffed foil pillow, crimped at top and bottom, yellow with a red band and a window of chips. */
    static ItemModels.Model chips() {
        int w = 10, h = 14, d = 5;
        VoxModel m = new VoxModel(w, h, d);
        int bag = mat(0xF0C234), band = mat(0xC8322A), crimp = metal(0xD9DCE0), chip = mat(0xE8B856);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            boolean crimped = y <= 1 || y >= h - 2;
            float puff = crimped ? 0 : (float) (Math.sin(Math.PI * (y - 1) / (h - 3)) * Math.sin(Math.PI * (x + 0.5) / w));
            int depth = crimped ? 1 : 1 + Math.round(puff * 2);
            int col = crimped ? ((x % 2 == 0) ? crimp : sh(crimp, 0.86f)) : y >= 8 && y <= 9 ? band : bag;
            if (!crimped && y >= 3 && y <= 6 && x >= 3 && x <= 6) col = (x + y) % 2 == 0 ? chip : sh(chip, 0.85f);
            for (int z = 2 - depth; z <= 2 + depth; z++) put(m, x, y, z, z == 2 + depth ? sh(col, 0.9f) : col);
        }
        return new ItemModels.Model(m, w / 2f, 0, d / 2f);
    }

    /** A bandage roll: white gauze wound round a hollow core, the loose end trailing down its side. */
    static ItemModels.Model bandage() {
        int w = 9, c = 4, h = 6;
        VoxModel m = new VoxModel(w, h, w);
        int gauze = mat(0xF3F1EA), shade = mat(0xDCD8CC), core = mat(0x8C8680);
        for (int y = 0; y < h; y++) {
            ring(m, c, y, 3.9f, 2.6f, y % 2 == 0 ? gauze : shade);
            ring(m, c, y, 1.3f, 0.6f, core);
        }
        for (int y = 0; y < h; y++) put(m, c + 4, y, c - 1, gauze);
        put(m, c + 4, 0, c - 2, gauze);
        return done(m);
    }

    /** A bouquet: green stems bundled in a kraft-paper cone, a crown of pink, red, white and yellow blooms over it. */
    static ItemModels.Model flowers() {
        int w = 13, c = 6, h = 22;
        VoxModel m = new VoxModel(w, h, w);
        int stem = mat(0x3E7A2E), paper = mat(0xC9A27A), tie = mat(0xD8455C), leaf = mat(0x5A9C3A);
        for (int y = 0; y < 4; y++) layer(m, c, y, 1.2f, stem);
        for (int y = 3; y < 15; y++) ring(m, c, y, 1.6f + (y - 3) * 0.36f, 1.1f, y == 6 ? tie : (y % 3 == 0 ? sh(paper, 0.92f) : paper));
        for (int y = 3; y < 15; y++) layer(m, c, y, Math.min(1.6f + (y - 3) * 0.36f - 1, 3.5f), stem);
        int[][] blooms = {{0, 17, 0, 0xE86A9A}, {-3, 16, 2, 0xD8303C}, {3, 16, -2, 0xF2F0EA}, {2, 16, 3, 0xF0C232}, {-3, 16, -3, 0xE86A9A}, {4, 15, 1, 0xD8303C}, {-1, 16, -4, 0xF0C232}, {-4, 15, 0, 0xF2F0EA}, {1, 18, -1, 0xD8303C}};
        for (int[] b : blooms) {
            int col = mat(b[3]);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) put(m, c + b[0] + x, b[1], c + b[2] + z, (x == 0 || z == 0) ? col : sh(col, 0.88f));
            put(m, c + b[0], b[1] + 1, c + b[2], mat(0xF6D04A));
            put(m, c + b[0], b[1] - 1, c + b[2], leaf);
        }
        for (int[] l : new int[][]{{-5, 14, 1}, {5, 14, -1}, {1, 14, 5}, {-1, 14, -5}}) { put(m, c + l[0], l[1], c + l[2], leaf); put(m, c + l[0] * 4 / 5, l[1] - 1, c + l[2] * 4 / 5, leaf); }
        return done(m);
    }

    /** A tin of pet food: a squat steel can with ridged sides, a ring-pull lid and a printed orange label with a paw. */
    /** Jim: black plastic, three dinners in it, held by the knot. Stand-in till South's back. */
    static ItemModels.Model trashBag() {
        int c = 9, h = 28; VoxModel m = new VoxModel(19, h, 19); int bag = mat(0x24262B);
        for (int y = 0; y < h; y++) {
            float r = y < 3 ? 6 + y * .8f : y < 14 ? 8.2f : y < 22 ? 8.2f - (y - 14) * .85f : y < 24 ? 1.2f : 1.2f + (y - 24) * .6f;
            layer(m, c, y, r, sh(bag, y % 5 == 0 ? 1.3f : y % 3 == 0 ? .8f : 1));
        }
        return new ItemModels.Model(m, m.sx / 2f, 23, m.sz / 2f);
    }
    static ItemModels.Model petFood() {
        int w = 11, c = 5, h = 7;
        VoxModel m = new VoxModel(w, h, w);
        int steel = metal(0xB8BEC6), label = mat(0xE08A2C), paw = mat(0x6A3A1E), cream = mat(0xF4E7C8);
        for (int y = 0; y < h; y++) {
            boolean lip = y == 0 || y == h - 1;
            layer(m, c, y, lip ? 4.5f : 4.2f, lip ? steel : y == 3 ? cream : label);
        }
        ring(m, c, h - 1, 4.5f, 1, sh(steel, 1.1f));
        ring(m, c, h - 1, 1.6f, 0.7f, sh(steel, 0.75f));
        put(m, c + 1, h - 1, c, sh(steel, 0.65f));
        // a paw print on the label, facing out
        int fz = c + 4;
        put(m, c, 1, fz, paw); put(m, c + 1, 1, fz, paw); put(m, c - 1, 1, fz, paw);
        put(m, c - 2, 2, fz - 1, paw); put(m, c, 2, fz, paw); put(m, c + 2, 2, fz - 1, paw);
        put(m, c - 1, 4, fz, paw); put(m, c + 1, 4, fz, paw);
        return done(m);
    }
}
