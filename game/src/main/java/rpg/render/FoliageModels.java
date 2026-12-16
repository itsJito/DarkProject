package rpg.render;

import rpg.world.Foliage;

/** Reusable plant silhouettes combined into chunks; shrubs have folded leaf geometry over a woody base. */
public final class FoliageModels {
    private FoliageModels() {}
    public static Meshes.Boxes model(Foliage.Kind kind,int seed) {
        Meshes.Boxes boxes=new Meshes.Boxes();int green=0x4C9628,light=0x7CBA3A,dark=0x2E6A2C;   // (0.2.0) the hand-painted grass's own greens
        switch(kind) {
            case FERN -> {
                for(int frond=0;frond<7;frond++) {
                    double angle=frond*Math.PI*2/7;
                    float px=0,py=0.015f,pz=0;
                    for(int step=1;step<=6;step++) {
                        float d=step*0.055f,y=0.02f+0.24f*(float)Math.sin(step*Math.PI/8),x=(float)Math.cos(angle)*d,z=(float)Math.sin(angle)*d;
                        boxes.rgb((x+px)/2,(y+py)/2,(z+pz)/2,Math.abs(x-px)+0.018f,Math.abs(y-py)+0.018f,Math.abs(z-pz)+0.018f,dark);
                        float width=(7-step)*0.014f;
                        for(int side:new int[]{-1,1})boxes.rgb(x-(float)Math.sin(angle)*width*side,y,z+(float)Math.cos(angle)*width*side,width*1.3f,0.022f,width,side>0?green:light);
                        px=x;py=y;pz=z;
                    }
                }
            }
            case TALL_GRASS -> {
                // (0.3.1, gamefixes: more tall grass variety) five forms of meadow grass, picked by the clump's seed: the
                // plain meadow clump, wild oats, foxtail, feather grass and a low blue-green tussock - so a drift of grass
                // is a mix of shapes, heights and colours, never one clump stamped over and over
                int form=Math.floorMod(seed>>>27,5);
                if(form==1) {
                    // wild oats: a few tall fine stems, the top third hung with drooping pale spikelets
                    for(int stem=0;stem<7;stem++){double a=stem*2.39;float x=(float)Math.cos(a)*0.08f,z=(float)Math.sin(a)*0.08f,h=0.85f+stem%3*0.14f;
                        float lx=(float)Math.cos(a)*0.06f,lz=(float)Math.sin(a)*0.06f;
                        for(int step=0;step<6;step++){float t=(step+0.5f)/6f;boxes.rgb(x+lx*t*t*2,h*t,z+lz*t*t*2,0.02f,h/6+0.01f,0.02f,step<3?green:0x9AAE58);}
                        for(int k=0;k<5;k++){float t=0.68f+k*0.065f,side=(k%2==0?1:-1)*0.05f;
                            boxes.rgb(x+lx*t*t*2+side*(float)Math.sin(a),h*t-0.05f,z+lz*t*t*2-side*(float)Math.cos(a),0.03f,0.08f,0.03f,k%2==0?0xD8CC8C:0xC4B474);}
                        boxes.rgb(x+(float)Math.cos(a)*0.16f*0.4f,0.12f,z+(float)Math.sin(a)*0.06f,0.16f,0.02f,0.03f,dark);}
                    break;
                }
                if(form==2) {
                    // foxtail: arching stems, each ending in a soft cylindrical head, green going to straw
                    for(int stem=0;stem<9;stem++){double a=stem*2.39+0.3;float x=((seed>>>stem)&3)*0.04f-0.06f,z=((seed>>>(stem+4))&3)*0.04f-0.06f,h=0.5f+stem%3*0.1f;
                        float lx=(float)Math.cos(a)*0.09f,lz=(float)Math.sin(a)*0.09f;
                        for(int step=0;step<5;step++){float t=(step+0.5f)/5f;boxes.rgb(x+lx*t*t*2,h*t,z+lz*t*t*2,0.022f,h/5+0.01f,0.022f,step%2==0?green:light);}
                        int head=stem%3==0?0xD6C27A:stem%3==1?0xA9BC62:0xC7C88A;
                        boxes.rgb(x+lx*2.1f,h+0.04f,z+lz*2.1f,0.06f,0.15f,0.06f,head);
                        boxes.rgb(x+lx*2.1f,h+0.04f,z+lz*2.1f,0.075f,0.1f,0.075f,head);}
                    for(int blade=0;blade<6;blade++){double a=blade*1.05;boxes.rgb((float)Math.cos(a)*0.09f,0.1f,(float)Math.sin(a)*0.09f,0.03f,0.2f,0.03f,blade%2==0?dark:green);}
                    break;
                }
                if(form==3) {
                    // feather grass: many fine blades arching over from a tight base, the tallest trailing a long silvery awn
                    for(int blade=0;blade<16;blade++){double a=blade*2.39;float h=0.55f+blade%4*0.11f,reach=0.16f+blade%3*0.07f;
                        float px=0,py=0,pz=0;
                        for(int step=1;step<=8;step++){float t=step/8f,x=(float)Math.cos(a)*reach*t*t,z=(float)Math.sin(a)*reach*t*t,y=h*(float)Math.sin(t*Math.PI*0.6);
                            boxes.rgb((x+px)/2,(y+py)/2,(z+pz)/2,Math.abs(x-px)+0.014f,Math.abs(y-py)+0.016f,Math.abs(z-pz)+0.014f,blade%3==0?0x8CAE52:blade%3==1?green:light);px=x;py=y;pz=z;}
                        if(blade%4==0)for(int k=1;k<=3;k++)boxes.rgb(px+(float)Math.cos(a)*0.035f*k,py-0.045f*k,pz+(float)Math.sin(a)*0.035f*k,0.018f,0.055f,0.018f,k==3?0xD8D6C8:0xEAE8DC);}
                    break;
                }
                if(form==4) {
                    // tussock: a dense low mound of fine blue-green blades, the outer ones splaying out (each blade one
                    // continuous run of overlapping segments)
                    for(int blade=0;blade<26;blade++){double a=blade*2.39;float r=0.02f+(blade%4)*0.03f,h=0.3f+(blade%5)*0.05f;
                        float x=(float)Math.cos(a)*r,z=(float)Math.sin(a)*r,lx=(float)Math.cos(a)*(0.03f+r*0.5f),lz=(float)Math.sin(a)*(0.03f+r*0.5f);
                        float px=x,py=0,pz=z;
                        for(int step=1;step<=5;step++){float t=step/5f,nx=x+lx*t*t*2,ny=h*t,nz=z+lz*t*t*2;
                            boxes.rgb((nx+px)/2,(ny+py)/2,(nz+pz)/2,Math.abs(nx-px)+0.02f,Math.abs(ny-py)+0.02f,Math.abs(nz-pz)+0.02f,blade%3==0?0x78A07A:blade%3==1?0x668E6C:0x92AE84);px=nx;py=ny;pz=nz;}}
                    break;
                }
                // (0.3.0, gamefixes: the tall grass taller) a clump knee- to hip-high: thirteen blades of three lengths, each
                // bowing outward as it rises, a few with seed heads
                for(int blade=0;blade<13;blade++) {
                    double a=blade*2.39+((seed>>>blade%9)&3)*0.4;
                    float x=((seed>>>(blade%7))&7)*0.03f-0.1f,z=((seed>>>(blade%11+3))&7)*0.03f-0.1f,h=0.72f+blade%4*0.17f+((seed>>>(blade%5+11))&3)*0.04f;
                    float lean=0.05f+blade%3*0.03f,lx=(float)Math.cos(a)*lean,lz=(float)Math.sin(a)*lean;
                    for(int step=0;step<6;step++){float t=(step+0.5f)/6f,bend=t*t;
                        boxes.rgb(x+lx*bend*3,h*t,z+lz*bend*3,0.03f-step*0.002f,h/6+0.01f,0.026f-step*0.002f,blade%3==0?light:blade%3==1?green:dark);}
                    if(blade%4==0)boxes.rgb(x+lx*3,h+0.05f,z+lz*3,0.045f,0.12f,0.045f,0xC8B878);
                }
            }
            case CLOVER -> {
                for(int stem=0;stem<6;stem++) {
                    double angle=stem*2.4;float x=(float)Math.cos(angle)*0.14f,z=(float)Math.sin(angle)*0.14f,y=0.045f+stem%3*0.025f;
                    boxes.rgb(x,y/2,z,0.018f,y,0.018f,dark);
                    for(int leaf=0;leaf<3;leaf++){double a=leaf*Math.PI*2/3;boxes.rgb(x+(float)Math.cos(a)*0.035f,y,z+(float)Math.sin(a)*0.035f,0.07f,0.02f,0.06f,leaf==0?light:green);}
                }
            }
            case REED -> {
                for(int stem=0;stem<5;stem++){float x=stem*0.07f-0.14f,z=(stem%2)*0.1f-0.05f,h=0.65f+stem%3*0.13f;
                    boxes.rgb(x,h/2,z,0.025f,h,0.025f,0x7CA444);boxes.rgb(x,h-0.03f,z,0.055f,0.16f,0.055f,0x6A4A32);
                    boxes.rgb(x+0.05f,h*0.35f,z,0.12f,0.025f,0.035f,green);}
            }
            case BRAMBLE -> {
                for(int stem=0;stem<5;stem++){double angle=stem*2.4;float x=(float)Math.cos(angle)*0.2f,z=(float)Math.sin(angle)*0.2f;
                    boxes.rgb(x,0.21f,z,0.025f,0.42f,0.025f,0x705336);
                    for(int leaf=0;leaf<4;leaf++)boxes.rgb(x+(leaf%2==0?0.06f:-0.06f),0.13f+leaf*0.085f,z,0.12f,0.035f,0.09f,leaf%2==0?dark:green);
                    if((stem&1)==0)boxes.rgb(x,0.36f,z-0.065f,0.035f,0.035f,0.035f,0x44283B);}
            }
            case WILDFLOWER -> {
                for(int stem=0;stem<4;stem++){float x=stem*0.075f-0.11f,z=(stem%2)*0.12f-0.06f,h=0.21f+stem%3*0.08f;
                    boxes.rgb(x,h/2,z,0.018f,h,0.018f,green);int petal=(seed&1)==0?0xE9DAA0:0xB991B9;
                    boxes.rgb(x,h,z,0.11f,0.025f,0.045f,petal);boxes.rgb(x,h,z,0.045f,0.025f,0.11f,petal);boxes.rgb(x,h+0.015f,z,0.03f,0.018f,0.03f,0xD1A644);}
            }
            case IVY -> {
                for(int strand=0;strand<3;strand++)for(int step=0;step<8;step++) {
                    float x=(strand-1)*0.15f+(float)Math.sin(step*1.7)*0.035f,y=step*0.17f;
                    boxes.rgb(x,y+0.08f,0.489f,0.018f,0.18f,0.018f,0x4E8A34);
                    boxes.rgb(x+(step%2==0?0.045f:-0.045f),y+0.08f,0.465f,0.12f,0.09f,0.035f,step%3==0?light:green);
                }
            }
            case MOSS -> {
                for(int row=0;row<5;row++)for(int col=0;col<6;col++)if(((row*7+col+seed)&3)!=0)
                    boxes.rgb((col-2.5f)*0.065f,row*0.055f+0.025f,0.48f,0.075f,0.065f,0.03f,(row+col)%2==0?0x4C7E30:0x6E9A3E);
            }
            case MUSHROOM -> {
                for(int stem=0;stem<4;stem++){float x=stem*0.08f-0.12f,z=(stem%2)*0.13f-0.06f,h=0.06f+stem%3*0.035f;
                    boxes.rgb(x,h/2,z,0.025f,h,0.025f,0xC7B99B);boxes.rgb(x,h,z,0.11f,0.035f,0.1f,0x9A6A45);boxes.rgb(x,h+0.025f,z,0.07f,0.025f,0.065f,0xB08B63);}
            }
            case SHRUB,BUSH -> {
                float scale=kind==Foliage.Kind.BUSH?1.7f:1;
                for(int stem=0;stem<4;stem++){double a=stem*2.4;float x=(float)Math.cos(a)*0.09f*scale,z=(float)Math.sin(a)*0.09f*scale;
                    boxes.rgb(x/2,0.13f*scale,z/2,Math.abs(x)+0.025f,0.26f*scale,Math.abs(z)+0.025f,0x66543B);}

            }
            case THISTLE -> {
                for(int stem=0;stem<3;stem++){float x=stem*0.09f-0.09f,z=(stem%2)*0.08f-0.04f,h=0.38f+stem*0.07f;
                    boxes.rgb(x,h/2,z,0.022f,h,0.022f,0x4E8C36);
                    for(int leaf=0;leaf<3;leaf++)boxes.rgb(x+(leaf%2==0?0.05f:-0.05f),0.08f+leaf*0.09f,z,0.1f,0.02f,0.04f,0x6AA84A);
                    boxes.rgb(x,h,z,0.055f,0.05f,0.055f,0x4E7E32);boxes.rgb(x,h+0.045f,z,0.065f,0.045f,0.065f,0x9A5CB4);}
            }
            case DAISY -> {
                for(int stem=0;stem<6;stem++){double a=stem*2.4;float x=(float)Math.cos(a)*0.12f,z=(float)Math.sin(a)*0.12f,h=0.1f+stem%3*0.04f;
                    boxes.rgb(x,h/2,z,0.015f,h,0.015f,green);
                    boxes.rgb(x,h,z,0.07f,0.016f,0.07f,0xF2EFE6);boxes.rgb(x,h+0.01f,z,0.026f,0.016f,0.026f,0xE8B83A);}
                for(int leaf=0;leaf<5;leaf++){double a=leaf*1.25;boxes.rgb((float)Math.cos(a)*0.06f,0.012f,(float)Math.sin(a)*0.06f,0.08f,0.015f,0.04f,light);}
            }
            case BLUEBELL -> {
                for(int stem=0;stem<5;stem++){float x=stem*0.07f-0.14f,z=(stem%2)*0.1f-0.05f,h=0.2f+stem%3*0.05f;
                    boxes.rgb(x,h/2,z,0.016f,h,0.016f,green);
                    for(int bell=0;bell<3;bell++)boxes.rgb(x+0.03f,h-bell*0.045f,z,0.035f,0.04f,0.035f,bell==0?0x6A78D8:0x5462C0);
                    boxes.rgb(x-0.04f,0.05f,z,0.03f,0.1f,0.012f,dark);}
            }
            case CATTAIL -> {
                for(int stem=0;stem<4;stem++){float x=stem*0.08f-0.12f,z=(stem%2)*0.09f-0.045f,h=0.8f+stem%2*0.18f;
                    boxes.rgb(x,h/2,z,0.02f,h,0.02f,0x7CA040);boxes.rgb(x,h-0.08f,z,0.05f,0.14f,0.05f,0x5A3A22);boxes.rgb(x,h+0.02f,z,0.01f,0.06f,0.01f,0x7CA040);
                    boxes.rgb(x+0.04f,h*0.45f,z,0.03f,h*0.7f,0.012f,green);}
            }
            case HEATHER -> {
                for(int tuft=0;tuft<9;tuft++){double a=tuft*2.4;float r=0.04f+tuft*0.018f,x=(float)Math.cos(a)*r,z=(float)Math.sin(a)*r,h=0.12f+tuft%3*0.03f;
                    boxes.rgb(x,h/2,z,0.04f,h,0.04f,0x4A7A30);boxes.rgb(x,h,z,0.05f,0.04f,0.05f,tuft%2==0?0xB06AA8:0x9A5A9A);}
            }
            case DOCK -> {
                // broad low leaves fanned from the root, a rusty seed spike in the middle
                for(int leaf=0;leaf<6;leaf++){double a=leaf*Math.PI/3+seed%3;float x=(float)Math.cos(a)*0.13f,z=(float)Math.sin(a)*0.13f;
                    boxes.rgb(x,0.04f+leaf%2*0.03f,z,Math.abs((float)Math.cos(a))*0.16f+0.07f,0.02f,Math.abs((float)Math.sin(a))*0.16f+0.07f,leaf%2==0?green:dark);}
                boxes.rgb(0,0.2f,0,0.02f,0.36f,0.02f,0x7A5A34);boxes.rgb(0,0.3f,0,0.05f,0.14f,0.05f,0x8C4A2A);
            }
            case BRACKEN -> {
                for(int frond=0;frond<5;frond++){double a=frond*Math.PI*2/5+0.3;float px=0,py=0,pz=0;
                    for(int step=1;step<=7;step++){float d=step*0.065f,y=0.03f+0.38f*(float)Math.sin(step*Math.PI/10),x=(float)Math.cos(a)*d,z=(float)Math.sin(a)*d;
                        boxes.rgb((x+px)/2,(y+py)/2,(z+pz)/2,Math.abs(x-px)+0.016f,Math.abs(y-py)+0.016f,Math.abs(z-pz)+0.016f,0x6A6A34);
                        float w=(8-step)*0.012f;boxes.rgb(x,y,z,w*2+0.03f,0.02f,w*2+0.03f,step%2==0?0x7A8A3C:0x8C9444);px=x;py=y;pz=z;}}
            }
            case SAPLING -> {
                boxes.rgb(0,0.25f,0,0.035f,0.5f,0.035f,0x78603E);
                for(int branch=0;branch<5;branch++){double a=branch*2.4;float x=(float)Math.cos(a)*0.09f,z=(float)Math.sin(a)*0.09f,y=0.2f+branch*0.075f;
                    boxes.rgb(x/2,y,z/2,Math.abs(x)+0.02f,0.02f,Math.abs(z)+0.02f,0x78603E);boxes.rgb(x,y+0.035f,z,0.17f,0.08f,0.14f,branch%2==0?light:green);}
            }
        }
        return boxes;
    }
    /** The heights the chunk's plants stand at (each its own mesh, drawn there - see {@link #chunk(Foliage.Chunk, int)}). */
    static int[] levels(Foliage.Chunk chunk) {
        java.util.TreeSet<Integer> l=new java.util.TreeSet<>();
        for(var plant:chunk.plants)if(!plant.removed)l.add(level(plant));
        return l.stream().mapToInt(Integer::intValue).toArray();
    }
    static int level(Foliage.Patch p){return (int)Math.floor(p.y+1e-3f);}
    /**
     * (0.4.1, gamefixes: foliage in the air) the plants of a chunk that stand at one height: a chunk on a slope is drawn
     * as one mesh per height, each set down at its own (the whole chunk was drawn at its corner's height, so on the large map's
     * hills its plants floated above the ground or sank into it); each plant still bends from its own root.
     */
    static float[] chunk(Foliage.Chunk chunk,int height) {
        Meshes.Boxes merged=new Meshes.Boxes();
        var leaves=new java.util.ArrayList<float[]>();
        for(var plant:chunk.plants)if(!plant.removed && level(plant)==height) {
            float co=(float)Math.cos(plant.facing),si=(float)Math.sin(plant.facing);
            // the plant's root, packed into the vertex alpha for the bend (model.vert): every part leans from it
            float root=2+Math.clamp(Math.round((plant.x-chunk.x)*16),0,255)+256*Math.clamp(Math.round((plant.z-chunk.z)*16),0,255);
            // Above the packed root range (2..65537), while remaining opaque to the mesh uploader's alpha test.
            if(plant.kind==Foliage.Kind.IVY || plant.kind==Foliage.Kind.MOSS)root=65538;
            // (0.3.5) woody growth gives far less to the wind and to a body than grass and fern (model.vert's stiff flag)
            else if(plant.kind==Foliage.Kind.BUSH || plant.kind==Foliage.Kind.SHRUB || plant.kind==Foliage.Kind.SAPLING)root+=131072;
            if(plant.kind==Foliage.Kind.BUSH || plant.kind==Foliage.Kind.SHRUB)leaves.add(crown(plant,chunk,root));
            for(float[] box:model(plant.kind,plant.seed).list) {
                float x=box[0],z=box[2];float wx=plant.x-chunk.x+co*x+si*z,wz=plant.z-chunk.z-si*x+co*z;
                // Keep the tiny voxels axis aligned when rotating a bank model; thickness remains real geometry.
                float sx=Math.abs(co)*box[3]+Math.abs(si)*box[5],sz=Math.abs(si)*box[3]+Math.abs(co)*box[5];
                merged.list.add(new float[]{wx,box[1],wz,sx,box[4],sz,box[6],box[7],box[8],root});
            }
        }
        float[] stems=merged.vertices();int size=stems.length;for(float[] part:leaves)size+=part.length;
        float[] mesh=java.util.Arrays.copyOf(stems,size);int at=stems.length;
        for(float[] part:leaves){System.arraycopy(part,0,mesh,at,part.length);at+=part.length;}
        return mesh;
    }
    /** A layered ellipsoid of closed, folded leaves: readable tips and shaded undersides, with no alpha halo. */
    private static float[] crown(Foliage.Patch plant,Foliage.Chunk chunk,float root) {
        float scale=plant.kind==Foliage.Kind.BUSH?1.7f:1;
        float[] mesh=new float[60*24*10];int at=0;
        int[] greens={0x3E6435,0x50763C,0x638547,0x74934E};
        for(int leaf=0;leaf<60;leaf++) {
            float level=(leaf+0.5f)/60,belly=(level-0.5f)/0.56f;
            double angle=leaf*2.399963+Math.floorMod(plant.seed,17)-plant.facing;
            float co=(float)Math.cos(angle),si=(float)Math.sin(angle);
            float radius=(float)Math.sqrt(Math.max(0,1-belly*belly))*0.25f*scale;
            float x=plant.x-chunk.x+co*radius,y=(0.12f+level*0.43f)*scale,z=plant.z-chunk.z+si*radius;
            float length=(0.18f+(leaf%3)*0.014f)*scale,width=0.11f*scale;
            float side=(float)Math.sqrt(Math.max(0,1-belly*belly));
            float dx=co*belly*length*0.5f,dz=si*belly*length*0.5f,dy=-side*length*0.5f;
            float wx=-si*width*0.5f,wz=co*width*0.5f;
            float[][] rim={{x-dx,y-dy,z-dz},{x+wx,y,z+wz},{x+dx,y+dy,z+dz},{x-wx,y,z-wz}};
            float[] ridge={x+co*side*0.022f*scale,y+belly*0.022f*scale,z+si*side*0.022f*scale};
            float[] under={x-co*side*0.009f*scale,y-belly*0.009f*scale,z-si*side*0.009f*scale};
            int color=greens[Math.clamp((int)(level*2)+(leaf%3==0?1:0),0,greens.length-1)];
            for(int edge=0;edge<4;edge++) {
                at=leafTriangle(mesh,at,ridge,rim[edge],rim[(edge+1)%4],color,edge%2==0?1:0.88f,root);
                at=leafTriangle(mesh,at,under,rim[(edge+1)%4],rim[edge],color,0.67f,root);
            }
        }
        return mesh;
    }
    private static int leafTriangle(float[] mesh,int at,float[] a,float[] b,float[] c,int color,float shade,float root) {
        float ux=b[0]-a[0],uy=b[1]-a[1],uz=b[2]-a[2],vx=c[0]-a[0],vy=c[1]-a[1],vz=c[2]-a[2];
        float nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx,length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
        for(float[] point:new float[][]{a,b,c}) {
            mesh[at++]=point[0];mesh[at++]=point[1];mesh[at++]=point[2];
            mesh[at++]=((color>>16)&255)/255f*shade;mesh[at++]=((color>>8)&255)/255f*shade;mesh[at++]=(color&255)/255f*shade;
            mesh[at++]=root;mesh[at++]=nx/length;mesh[at++]=ny/length;mesh[at++]=nz/length;
        }
        return at;
    }

}
