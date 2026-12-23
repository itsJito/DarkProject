package rpg.render;

/** A thin convex meniscus. The contact line is pinned by small imperfections in the ground. */
final class BloodSurface {
    private BloodSurface() {}
    private static final int N=64;
    private static final float[] R={0,.33f,.64f,.83f,.93f,.98f,1};
    private static final float[] Y={.009f,.0088f,.0085f,.008f,.007f,.005f,.001f};
    private static final float[] SLOPE={0,.003f,.006f,.018f,.06f,.18f,.56f};
    private static final float[] RED={.25f,.27f,.32f,.37f,.47f,.55f,.29f};

    static float[] mesh(int seed) {
        float[] v=new float[N*(R.length-1)*60];
        float[][][] rings=new float[R.length][N][];
        for(int i=0;i<N;i++) {
            double angle=i*2*Math.PI/N, phase=seed*2.39996;
            float x=(float)Math.cos(angle), z=(float)Math.sin(angle);
            double ripple=.12*Math.sin(angle*3+phase)+.08*Math.cos(angle*5-phase)
                    +.035*Math.sin(angle*9+phase)+.026*Math.sin(angle*17-phase)+.014*Math.cos(angle*23+phase);
            for(int j=0;j<R.length;j++) {
                float r=R[j], edge=r*(float)(1+ripple*r);
                float nx=x*SLOPE[j]+.013f*r*(float)Math.sin(angle*4+phase);
                float nz=z*SLOPE[j]+.009f*r*(float)Math.cos(angle*6-phase);
                float glint=j==5 ? .26f*(float)Math.pow(Math.max(0,Math.cos(angle*5-phase)),16) : 0;
                float inv=1/(float)Math.sqrt(1+nx*nx+nz*nz);
                rings[j][i]=new float[]{x*edge,Y[j],z*edge,RED[j]+glint,.012f+glint*.68f,.018f+glint*.63f,1,nx*inv,inv,nz*inv};
            }
        }
        int k=0;
        for(int j=1;j<R.length;j++) for(int i=0;i<N;i++) {
            int next=(i+1)%N;
            float[] a=rings[j-1][i],b=rings[j-1][next],c=rings[j][next],d=rings[j][i];
            for(float[] p:new float[][]{a,b,c,a,c,d}) { System.arraycopy(p,0,v,k,10); k+=10; }
        }
        return v;
    }
}
