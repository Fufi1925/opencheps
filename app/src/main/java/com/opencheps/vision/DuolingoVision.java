package com.opencheps.vision;

import android.graphics.Bitmap;

/** Duolingo dark theme: full-width board, signed rank transitions and pixel-derived templates. */
public final class DuolingoVision {
    private static final String[] TEMPLATES = {
        "r000046640000004997799500019754457910038620025830047600005740045467774530027445544620005534444600000811116100000844448000000386684000000002300000",
        "n000754664000000babaab900001b67777b0001aa65666a0008a762666a00087666666a0002bad4325a00000886566a00000866666a00000866666a000002a988a400000002540000",
        "b0000267200000000544600000000642700000003864730000028764752000086644aa8000184446a4730018444444720007544444800001843348200000052251000000001200000",
        "q000106701000005cabbac700027aa99aa9205bb930028bb71974012027a101a646646a10003a6666860000096666a000000778969000000667758000000196692000000003400000",
        "k000029a20000000192182000038894298840184579875472364466764445274444444454075444444480018566665820001987779200000535635000000075471000000001200000",
        "b0000288300000000666700000000664800000003a8694000002a986963000098966cca0001a6668c693001a666666930009766666a0000197556a200000074471000000002200000",
        "n000644554000000a89889700001a454559000198434448000775404448000754444438000198a2103800001764344800000844444800000744444800000177668300000002430000",
        "r000057750000005bb99bb60001b976679b3003b842248a5003a821118950038699996650019667766830006756667700000a33339100000a6666a0000004a88a5000000004400000",
        "p2000000000002000044100002000998a200020048a8670002005776670002001a66930002002a339400020087666a000200a66669200200a6666a1002003a88a5000200003410000",
        "p000000000000000003410000000186681000000557556000000545446000000284472000000281173000000744449000000844447200000844448100000386684000000002200000",
        "P20000000000020000120000020008ffb00002001ffff40002002ffff50002000cfff00002000eeef10002005ffff9000200cfffff0002009ffffd0002000affc1000200000000000",
        "P0000000000000000012000000000affb00000002ffff30000003ffff40000000efff00000000ffff00000008ffffa000000ffffff000000cfffff0000000cffd1000000000000000",
        "R20000441000020199ffd810020dfffffff0020ffffffff0020ffffffff0020ffffffff0020cffffffe00201ffffff200200dfffff000200bfffff0002001efff3000200000000000",
        "N000511431000000ffffff700000fffffff0000dffffffd0008fffefffd0006fffffffd0000addffefd000004fffffd000008fffffc000006fffffb0000009fffc100000000100000",
        "B00000570000000001ff3000000003ff600000002ffff2000001fffff410000afffffec0000ffffffff0000ffffffff00007ffffff900000affffc0000001beec1000000002300000",
        "Q000004400000002f9ff9f500036ffffff9300fffdbbcfff202ffaddaef30003ffffff700000cfffff0000006ffffa0000003ffff70000001ffff300000005bc60000000000000000",
        "K000007b000000000cffe000001cfffeffd300efffffffff00ffffffffff40ffffffffff106ffffffffa0009ffffffc00000efffff0000006ffff60000001affb1000000002300000",
        "B00000560000000000ff3000000003ff600000001ffff2000001effff4100009ffffdcb0000efffffff0000efffffff00006ffffff9000008ffffb00000009cca1000000001200000",
        "N000521431000000ffffff700000fffffff0000efffffff0009ffffffff0007ffffffff0000bfefffff000003ffffff000008fffffe000005fffffc000000afffe100000000200000",
        "R00001441000200199ffb810200bfffffff0200fffdcfff0200ffddddff0200dfffffff0200affffffd02001ffffff102000cfeefe002000bffffd0020001dffe2002000000000002",
        "P0000377200000002ffff3000000cffffe000000ffffff000000cfffff0000002ffff40000005ffff8000000ffffff100006ffffff90000bffffffe00007ffffffa00000efffff000"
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
            int[] feature=new int[144]; int n=0,occupied=0,bright=0;
            int bg=((r+c)&1)==0?48:29;
            for(int yy=0;yy<12;yy++) for(int xx=0;xx<12;xx++) {
                int x0=board.left+(int)((c+.04+xx*.92/12)*cell);
                int x1=Math.max(x0+1,board.left+(int)((c+.04+(xx+1)*.92/12)*cell));
                int y0=board.top+(int)((r+.04+yy*.92/12)*cell);
                int y1=Math.max(y0+1,board.top+(int)((r+.04+(yy+1)*.92/12)*cell));
                double acc=0; int count=0;
                for(int y=y0;y<Math.min(h,y1);y++) for(int x=x0;x<Math.min(w,x1);x++) {
                    // A narrow border can contain the app’s own square highlight.
                    double edgeX = (x + .5 - board.left) / cell - c;
                    double edgeY = (y + .5 - board.top) / cell - r;
                    if (Math.min(Math.min(edgeX, 1 - edgeX), Math.min(edgeY, 1 - edgeY)) < .07) continue;
                    acc += lum(px[y*w+x]); count++;
                }
                int v=Math.max(0,Math.min(15,(int)Math.round(((count==0?bg:acc/count)-bg)/9)));
                feature[n++] = v;
                if (v >= 2) occupied++;
                if (v >= 13) bright++;
            }
            // Small legal-move indicators and thin overlay lines are not pieces.
            if(occupied<20) {grid[r][c]='.';continue;}
            int best=Integer.MAX_VALUE;char label='.';
            // In the dark theme white pieces have broad bright fills. Dark pieces
            // have thin pale outlines and almost no near-white pixels.
            for(int i=0;i<PROTOTYPES.length;i++) {
                char candidate = TEMPLATES[i].charAt(0);
                if (bright >= 16 && Character.isLowerCase(candidate)) continue;
                if (bright <= 2 && Character.isUpperCase(candidate)) continue;
                int dist=0;
                for(int j=0;j<144;j++) {int d=feature[j]-PROTOTYPES[i][j];dist+=d*d;}
                if(dist<best) {best=dist;label=TEMPLATES[i].charAt(0);}
            }
            grid[r][c]=label;
        }
        return grid;
    }
}
