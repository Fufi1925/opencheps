import com.opencheps.vision.PositionTracker;
import com.opencheps.util.Side;
public class PositionTrackerTest {
    static char[][] grid(String... rows){char[][] g=new char[8][];for(int i=0;i<8;i++)g[i]=rows[i].toCharArray();return g;}
    static char[][] start(){return grid("rnbqkbnr","pppppppp","........","........","........","........","PPPPPPPP","RNBQKBNR");}
    static void move(char[][] g,String a,String b){int ar=8-(a.charAt(1)-'0'),ac=a.charAt(0)-'a',br=8-(b.charAt(1)-'0'),bc=b.charAt(0)-'a';g[br][bc]=g[ar][ac];g[ar][ac]='.';}
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);System.out.println("PASS "+message);}
    static PositionTracker.Match match(PositionTracker.State s,char[][] g){return PositionTracker.match(s,g,Side.WHITE);}
    public static void main(String[] args){
        char[][] g=start();PositionTracker.State s=PositionTracker.begin(g,Side.WHITE,Side.WHITE);
        check(s.fen().contains(" w KQkq - "),"initial castling rights");
        check(match(s,g).plies==0,"unchanged");
        move(g,"e2","e4");PositionTracker.Match m=match(s,g);
        check(m!=null&&m.plies==1&&m.state.turn==Side.BLACK&&m.state.fen().contains(" e3 "),"ordinary move and en passant target");
        g[4][4]='B';m=match(s,g);check(m!=null&&m.errors==1&&m.state.grid(Side.WHITE)[4][4]=='P',"same-colour classifier error recovery");
        g[4][4]='P';move(g,"e7","e5");m=match(s,g);check(m!=null&&m.plies==2&&m.state.turn==Side.WHITE,"skipped intermediate frame");
        g=start();move(g,"e7","e5");check(match(s,g)==null,"reject wrong turn");
        g=start();move(g,"e2","e5");check(match(s,g)==null,"reject illegal pawn move");
        g=grid("....k...","........","........","...p....","....P...","........","........","....K...");
        s=PositionTracker.begin(g,Side.WHITE,Side.WHITE);move(g,"e4","d5");m=match(s,g);check(m!=null&&m.plies==1,"capture");
        g=grid("....k...","P.......","........","........","........","........","........","....K...");
        s=PositionTracker.begin(g,Side.WHITE,Side.WHITE);move(g,"a7","a8");g[0][0]='Q';m=match(s,g);check(m!=null&&m.state.grid(Side.WHITE)[0][0]=='Q',"promotion");
        g=grid("....k...","...p....","........","....P...","........","........","........","....K...");
        s=PositionTracker.begin(g,Side.WHITE,Side.BLACK);move(g,"d7","d5");m=match(s,g);check(m!=null,"double pawn");s=m.state;move(g,"e5","d6");g[3][3]='.';m=match(s,g);check(m!=null&&m.plies==1,"en passant");
        g=start();s=PositionTracker.begin(g,Side.WHITE,Side.WHITE);String[][] line={{"g1","f3"},{"a7","a6"},{"e2","e3"},{"a6","a5"},{"f1","e2"},{"b7","b6"}};
        for(String[] step:line){move(g,step[0],step[1]);m=match(s,g);check(m!=null,"setup "+step[0]+step[1]);s=m.state;}
        move(g,"e1","g1");move(g,"h1","f1");m=match(s,g);check(m!=null&&m.plies==1&&!m.state.fen().contains("KQ"),"castling");
        System.out.println("All tracking regression tests passed.");
    }
}