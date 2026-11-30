package com.opencheps.vision;

import android.graphics.Bitmap;

/** Local, screenshot-derived Duolingo dark-theme prototype classifier. */
public final class DuolingoVision {
    private static final String[] TEMPLATES = {
        "r00996556a90008653333569009633333368009630000368008536225358009335666338008333333338000a333333900006300003800006333333800000833338000000089990000",
        "r00b97777aa000b77444577700a74455547a00974000047b00974644857a00944777855a00a44444445a000a544554a00009510014700009444444600000a444490000000aaab0000",
        "n0007a7777b0000075755570000a7444445000a755044450097445444450006545445450005aa90005500000a44444500000944444500000944444500000a44444a0000007abaa000",
        "n001596556900000536334570009633333370095330333370853331333370083333332370019880003370000933333370000633333370000633333370000923333800000058999000",
        "b000093390000000081180000000143342000000855339000008553350800093633399390083333393390093333333390053333333340009333333900000800008000000079970000",
        "b0000a45b0000000092390000000165550000000a7755b00000a775551a000a47545ab4a00a44554a44a00b55544444a004455444446000b554444a00000a0000a00000008aa90000",
        "q00aa4892ab1000a777777900aab7200379aaa4800000075b0a40054014a000954444440000a444555a0000095455a000000a5775a000000b4655a000000b0540a0000000aaaa0000",
        "k000060060000069930009930923465165338533456665338333333333335833333333339053333333380024355563600009555566900001965669000000800008000000049960000",
        "p0000000000000000b54b0000000b5745a000000a5755a000000b4455a0000000945a0000000a4453a000000944457000009554454a00005455555a00000a4555b0000000aaab0000",
        "p000000000000000093390000000735339000000836339000000933339000000083390000000633327000000833339100003333333400001333332000000933339000000098990000",
        "R0000ffff000000ffffffff0000fffeefff1001ff9999ff2000fffaafff2000ffffffff1000ffffffff00000ffffff000000fb99bf000000ffffff000000ffffff000000003300000",
        "R0000ffff100000ffeeedff0001fedcdedf0002fe8888ef0002fee99fef0001eeffffee0000deeedeee00001eeeeed000000da889e000000edeeee000000deeeed000000001400000",
        "N000fffffff00000fefdeef0000ffeeeeed000ffdd8eeee000fdeeaeeee000eeeeeeeee0000dbe888ee00000ceeddee00000edeeeee00000deeeeee000000eeeee800000000e50000",
        "B00000ee000000000088100000000efed0000000effed200000effeee180000efedeb8d0009eeddedeed006eeeeeeee6000eeeeeeee00000eeeeee00000088dd88000000008710000",
        "Q00ff0ff0ff0000ffffffff00ffff8888ffff0ef888888fd001e88ed89e1000ceddeded00000eeeeed000000deeeee000000deffec0000008eeee600000008aa80000000000000000",
        "K0000faaf000000ffaaaaff000ffffaaffff0fffffffffffffffffffffffffffffffffffe0ffffffffff000ffffffff00000ffffff0000009ffff900000059efa7000000009a10000",
        "P00000000000000003ee100000000efde1000000befded0000001eeee30000000deed00000000edde0000000eeeeee000000eeeeee000000eeeeee000000eeeeed00000000bb00000",
        "P00000000000000002ff200000000ffff10000006ffffb0000000ffff00000000ffff00000000ffff1000000ffffff000000ffffff000000ffffff000000dfffff00000000cd00000",
        "P0000ffff0000000ffffff000000ffffff000000ffffff000000fffffe00000009ff90000001ffdcff000000ffffff00000ffffffff0000ffffffff0000ffffffff0000ffffffff00"
    };
    private static final int[][] PROTOTYPES = new int[TEMPLATES.length][144];
    static {
        for (int i=0;i<TEMPLATES.length;i++) {
            for (int j=0;j<144;j++) PROTOTYPES[i][j]=Character.digit(TEMPLATES[i].charAt(j+1),16);
        }
    }

    private static double score(int[] pixels,int w,int x,int y,int s) {
        float cell=s/8f;
        int sum=0;
        for(int r=0;r<8;r++) for(int c=0;c<8;c++) {
            boolean light=((r+c)&1)==0;
            int tr=light?39:23, tg=light?52:31, tb=light?59:37;
            for(int dy=0;dy<2;dy++) for(int dx=0;dx<2;dx++) {
                int xx=x+(int)((c+(dx==0?.10f:.90f))*cell);
                int yy=y+(int)((r+(dy==0?.10f:.90f))*cell);
                int p=pixels[yy*w+xx];
                int d=Math.abs(((p>>16)&255)-tr)+Math.abs(((p>>8)&255)-tg)+Math.abs((p&255)-tb);
                sum+=Math.max(0,35-d);
            }
        }
        return sum/(256.0*35);
    }
    public static BoardDetector.Board locate(Bitmap bmp) {
        int w=bmp.getWidth(),h=bmp.getHeight();
        if(w<80 || h<w) return null;
        int[] pixels=new int[w*h];
        bmp.getPixels(pixels,0,w,0,0,w,h);
        double best=0; int bx=0,by=0,bs=0;
        int step=Math.max(1,w/180), min=(int)(w*.92);
        for(int s=w;s>=min;s-=step) {
            for(int x:new int[]{0,(w-s)/2,w-s}) {
                for(int y=0;y+s<=h;y+=step) {
                    double v=score(pixels,w,x,y,s);
                    if(v>best) {best=v;bx=x;by=y;bs=s;}
                }
            }
        }
        if(best<.68) return null;
        int ax=bx,ay=by,as=bs;
        for(int s=Math.max(min,as-3);s<=Math.min(w,as+3);s++) {
            for(int x=Math.max(0,ax-3);x<=Math.min(w-s,ax+3);x++)
                for(int y=Math.max(0,ay-3);y<=Math.min(h-s,ay+3);y++) {
                    double v=score(pixels,w,x,y,s);
                    if(v>best) {best=v;bx=x;by=y;bs=s;}
                }
        }
        return new BoardDetector.Board(bx,by,bs,best,true);
    }
    public static char[][] classify(Bitmap bmp,BoardDetector.Board board) {
        int w=bmp.getWidth(), h=bmp.getHeight();
        int[] px=new int[w*h]; bmp.getPixels(px,0,w,0,0,w,h);
        char[][] grid=new char[8][8];
        float cell=board.square;
        for(int r=0;r<8;r++) for(int c=0;c<8;c++) {
            int[] feature=new int[144]; int n=0, occupied=0;
            int bg=((r+c)&1)==0?48:29;
            for(int yy=0;yy<12;yy++) for(int xx=0;xx<12;xx++) {
                int x=Math.max(0,Math.min(w-1,(int)(board.left+(c+.5f+((xx+.5f)/12-.5f)*.8f)*cell)));
                int y=Math.max(0,Math.min(h-1,(int)(board.top+(r+.5f+((yy+.5f)/12-.5f)*.8f)*cell)));
                int p=px[y*w+x];
                float lum=.299f*((p>>16)&255)+.587f*((p>>8)&255)+.114f*(p&255);
                int v=Math.max(0,Math.min(15,Math.round((lum-bg)/12)));
                feature[n++]=v; if(v>=2) occupied++;
            }
            if(occupied<22) {grid[r][c]='.';continue;}
            int best=Integer.MAX_VALUE;char label='.';
            for(int i=0;i<PROTOTYPES.length;i++) {
                int dist=0;
                for(int j=0;j<144;j++) {int d=feature[j]-PROTOTYPES[i][j];dist+=d*d;}
                if(dist<best) {best=dist;label=TEMPLATES[i].charAt(0);}
            }
            grid[r][c]=label;
        }
        return grid;
    }
}
