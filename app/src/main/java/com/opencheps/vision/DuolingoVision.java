package com.opencheps.vision;

import android.graphics.Bitmap;

/** Duolingo dark theme: full-width board, signed rank transitions and pixel-derived templates. */
public final class DuolingoVision {
    private static final String[] TEMPLATES = {
        "r029a9789a920097644446780097420024790097300003780085455554570084467764470074444444460028334432810007311114600006544445600001954459100000059950000",
        "r03bcb99bcb200aa8666689a00ba6422469b00b95000059a00a76777767900a668998669009666666678002a556655a10008633336800007766667700002b7667b20000007bb70000",
        "n006888777a30007745444670069643444570397430444570674443444570184573432570058b71003570002944444570003744444560002844444550000764445910000039a95000",
        "n007aba99ac4000886766788008b8666667804b96616667807966656667801a679665478005ad93235780002b66666780003966666780003a66666770000986667b2000004acb6000",
        "b000064470000000192291000000776467000006776457200038774489b400846445b9580084444584490094444444480067444444750007744447700000610016000000038820000",
        "b0000966800000001a44a100000099868800000799967920004a9966abd400a79767db7a00a66667a66a00a66666666a0079666666960008a66669810000841138000000039940000",
        "q02ccdaaccc2035caa99aac53bbb720027bbbb7700010077b1b63155136b104a666666a40009766667900003a67769400001a6996a100001a6776a10000096336900000006bc50000",
        "k00046006400018789239878194468888644974467887544774444444444794444444444a284444444482058676676850006987779600000857758000000530035000000028820000",
        "p000014410000000385583000000867548000000846448000000744447000000471174000000853348000004744447400007544444700006544445600001954459000000049940000",
        "p0000155100000004a87a400000098a76a000000a7876a00000097667900000049339400000097557a00000496666a400008766667800007766667700001a7667b10000005bb60000",
        "R0086ffff670006ffffffff600bfffddfffb00bffbbbbffb009ffffffffa009ffffffff9003ffffffff30007ffffff700004feeeef400003ffffff300000cffffc000000005500000",
        "R0096ffff680006ffffffff600dffffffffc00cffddddffc00bffffffffa00affffffff9003ffffffff30008ffffff800005ffffff500004ffffff400000dffffd000000016610000",
        "N005fffffff00005fffffff5004ffffffff500ffffcffff401fffffffff400fffffffff400288fedeff40000dffffff40000fffffff40000fffffff200005fffffb00000004960000",
        "N005fffffff00005fffffff6005ffffffff600ffffeffff601fffffffff600fffffffff500299ffffff50000fffffff50000fffffff50000fffffff300006fffffc00000005b70000",
        "B00005ff5000000007ff800000004ffff5000003fffff700001ffffff7a1008fffffdef800cffffffffc00affffffffa003ffffffff30005ffffff5000006effd6000000027720000",
        "B00005ff5000000008ff900000005ffff6000003fffff800001ffffff9b1009ffffffff900dffffffffd00bffffffffb003ffffffff30006ffffff6000008ffff8000000039930000",
        "Q00ffcffcff0022ffffffff32ffffdbbdffff2ffbbbbabff205fecffcef5000bffffffb00003ffffff300000ffffff000000dffffd0000009ffff90000002beeb2000000002200000",
        "K0001ffff00000afffeefffa09ffffffffff9ffffffffffffffffffffffffbffffffffffb0ffffffffff003ffffffff30005ffffff500000ffffff0000007effe7000000039930000",
        "P0000000000000001dffd10000008ffff8000000bffffb0000006ffff60000001effe00000006ffff6000001ffffff100004ffffff400003ffffff300000affffa000000004400000",
        "P0000000000000001ffff10000009ffff9000000cffffc0000007ffff70000001ffff10000007ffff7000001ffffff100005ffffff500003ffffff400000bffffb000000005500000"
    };
    private static final int[][] PROTOTYPES = new int[TEMPLATES.length][144];
    static {
        for(int i=0;i<TEMPLATES.length;i++) for(int j=0;j<144;j++)
            PROTOTYPES[i][j]=Character.digit(TEMPLATES[i].charAt(j+1),16);
    }
    private static double lum(int p) {
        return .299*((p>>16)&255)+.587*((p>>8)&255)+.114*(p&255);
    }
    private static double score(int[] pixels,int w,int y) {
        double cell=w/8.0;
        int sum=0;
        for(int r=0;r<8;r++) for(int c=0;c<8;c++) {
            boolean light=((r+c)&1)==0;
            int tr=light?39:23, tg=light?52:31, tb=light?59:37;
            for(int dy=0;dy<2;dy++) for(int dx=0;dx<2;dx++) {
                int xx=(int)((c+(dx==0?.10:.90))*cell);
                int yy=y+(int)((r+(dy==0?.10:.90))*cell);
                int p=pixels[yy*w+xx];
                int d=Math.abs(((p>>16)&255)-tr)+Math.abs(((p>>8)&255)-tg)+Math.abs((p&255)-tb);
                sum+=Math.max(0,35-d);
            }
        }
        double palette=sum/(256.0*35);
        if(palette<.55) return 0;
        double edges=0;
        for(int r=0;r<7;r++) for(int c=0;c<8;c++) {
            int x=(int)((c+.09)*cell);
            int y0=y+(int)((r+1-.065)*cell),y1=y+(int)((r+1+.065)*cell);
            double diff=lum(pixels[y0*w+x])-lum(pixels[y1*w+x]);
            if(((r+c)&1)!=0) diff=-diff;
            edges+=Math.max(0,Math.min(1,diff/18));
        }
        return .6*palette+.4*edges/56;
    }
    public static BoardDetector.Board locate(Bitmap bmp) {
        int w=bmp.getWidth(),h=bmp.getHeight();
        if(w<80 || h<w) return null;
        int[] pixels=new int[w*h];
        bmp.getPixels(pixels,0,w,0,0,w,h);
        double best=0; int by=0;
        // The observed Duolingo board is edge-to-edge; do not shrink it to a sub-grid.
        for(int y=0;y+w<=h;y++) {
            double q=score(pixels,w,y);
            if(q>best) {best=q;by=y;}
        }
        return best>=.72 ? new BoardDetector.Board(0,by,w,best,true) : null;
    }
    public static char[][] classify(Bitmap bmp,BoardDetector.Board board) {
        int w=bmp.getWidth(),h=bmp.getHeight();
        int[] px=new int[w*h]; bmp.getPixels(px,0,w,0,0,w,h);
        char[][] grid=new char[8][8];
        double cell=board.side/8.0;
        for(int r=0;r<8;r++) for(int c=0;c<8;c++) {
            int[] feature=new int[144]; int n=0,occupied=0;
            int bg=((r+c)&1)==0?48:29;
            for(int yy=0;yy<12;yy++) for(int xx=0;xx<12;xx++) {
                double acc=0;
                for(int dy=-1;dy<=1;dy++) for(int dx=-1;dx<=1;dx++) {
                    int x=Math.max(0,Math.min(w-1,(int)(board.left+(c+.5+((xx+.5)/12-.5)*.8+dx*.018)*cell)));
                    int y=Math.max(0,Math.min(h-1,(int)(board.top+(r+.5+((yy+.5)/12-.5)*.8+dy*.018)*cell)));
                    acc+=lum(px[y*w+x]);
                }
                int v=Math.max(0,Math.min(15,(int)Math.round((acc/9-bg)/9)));
                feature[n++]=v; if(v>=2) occupied++;
            }
            // Small legal-move indicators and thin overlay lines are not pieces.
            if(occupied<28) {grid[r][c]='.';continue;}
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
