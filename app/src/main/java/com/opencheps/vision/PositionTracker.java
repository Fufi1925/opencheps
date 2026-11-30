package com.opencheps.vision;

import com.opencheps.util.Side;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Rule-checked position reconciliation. All internal boards use White's orientation. */
public final class PositionTracker {
    private static final String START="rnbqkbnrpppppppp................................PPPPPPPPRNBQKBNR";
    private static final int WK=1,WQ=2,BK=4,BQ=8;
    public static final class State {
        final char[] board;
        public final Side turn;
        final int rights,ep,half,full;
        State(char[] b,Side t,int c,int e,int h,int f) {board=b;turn=t;rights=c;ep=e;half=h;full=f;}
        public char[][] grid(Side view) {
            char[][] out=new char[8][8];
            for(int i=0;i<64;i++){int j=view==Side.BLACK?63-i:i;out[j/8][j%8]=board[i];}
            return out;
        }
        public String fen() {
            StringBuilder s=new StringBuilder();
            for(int r=0;r<8;r++){int empty=0;for(int f=0;f<8;f++){
                char p=board[r*8+f];if(p=='.'){empty++;continue;}
                if(empty>0){s.append(empty);empty=0;}s.append(p);
            }if(empty>0)s.append(empty);if(r!=7)s.append('/');}
            s.append(turn==Side.WHITE?" w ":" b ");
            if(rights==0)s.append('-');else {if((rights&WK)!=0)s.append('K');if((rights&WQ)!=0)s.append('Q');if((rights&BK)!=0)s.append('k');if((rights&BQ)!=0)s.append('q');}
            s.append(' ');if(ep<0)s.append('-');else s.append((char)('a'+ep%8)).append(8-ep/8);
            return s.append(' ').append(half).append(' ').append(full).toString();
        }
    }
    public static final class Match {
        public final State state;
        public final int plies,errors;
        Match(State s,int p,int e){state=s;plies=p;errors=e;}
    }
    private static char[] flatten(char[][] grid,Side view){
        char[] b=new char[64];for(int i=0;i<64;i++){int j=view==Side.BLACK?63-i:i;char p=grid[j/8][j%8];b[i]=p==0?'.':p;}return b;
    }
    public static State begin(char[][] grid,Side view,Side turn){
        char[] b=flatten(grid,view);boolean initial=START.equals(new String(b))&&turn==Side.WHITE;
        return new State(b,turn,initial?15:0,-1,0,1);
    }
    private static Side other(Side s){return s==Side.WHITE?Side.BLACK:Side.WHITE;}
    private static boolean owns(char p,Side s){return p!='.'&&Character.isUpperCase(p)==(s==Side.WHITE);}
    private static boolean inside(int r,int c){return r>=0&&r<8&&c>=0&&c<8;}
    private static int rookRight(int p){switch(p){case 63:return WK;case 56:return WQ;case 7:return BK;case 0:return BQ;default:return 0;}}
    private static boolean attacks(char[] b,int a,int z){
        int dr=z/8-a/8,dc=z%8-a%8,ar=Math.abs(dr),ac=Math.abs(dc);
        if(a==z)return false;
        switch(Character.toLowerCase(b[a])){
            case 'p':return ac==1&&dr==(Character.isUpperCase(b[a])?-1:1);
            case 'n':return ar*ac==2;
            case 'k':return Math.max(ar,ac)==1;
            case 'b':if(ar!=ac)return false;break;
            case 'r':if(dr!=0&&dc!=0)return false;break;
            case 'q':if(dr!=0&&dc!=0&&ar!=ac)return false;break;
            default:return false;
        }
        int r=a/8+Integer.signum(dr),c=a%8+Integer.signum(dc);
        while(r!=z/8||c!=z%8){if(b[r*8+c]!='.')return false;r+=Integer.signum(dr);c+=Integer.signum(dc);}
        return true;
    }
    private static boolean attacked(char[] b,int square,Side by){
        for(int i=0;i<64;i++)if(owns(b[i],by)&&attacks(b,i,square))return true;return false;
    }
    private static boolean safe(char[] b,Side side){
        char king=side==Side.WHITE?'K':'k';
        for(int i=0;i<64;i++)if(b[i]==king)return !attacked(b,i,other(side));return false;
    }
    private static void add(List<State> out,State s,int from,int to,char promo,boolean ep,boolean castle){
        char[] b=s.board.clone();char p=b[from],victim=b[to];b[from]='.';b[to]=promo==0?p:promo;
        if(ep)b[to+(s.turn==Side.WHITE?8:-8)]='.';
        if(castle){int rf=to>from?from+3:from-4,rt=to>from?from+1:from-1;b[rt]=b[rf];b[rf]='.';}
        if(!safe(b,s.turn))return;
        int rights=s.rights;
        if(p=='K')rights&=~(WK|WQ);if(p=='k')rights&=~(BK|BQ);
        if(Character.toLowerCase(p)=='r')rights&=~rookRight(from);
        if(Character.toLowerCase(victim)=='r')rights&=~rookRight(to);
        boolean pawn=Character.toLowerCase(p)=='p';
        int target=pawn&&Math.abs(to-from)==16?(to+from)/2:-1;
        out.add(new State(b,other(s.turn),rights,target,pawn||victim!='.'||ep?0:s.half+1,s.full+(s.turn==Side.BLACK?1:0)));
    }
    private static void pawnMove(List<State> out,State s,int a,int z,boolean ep){
        if(z/8==0||z/8==7){for(char p:"qrbn".toCharArray())add(out,s,a,z,s.turn==Side.WHITE?Character.toUpperCase(p):p,ep,false);}
        else add(out,s,a,z,(char)0,ep,false);
    }
    private static List<State> legal(State s){
        List<State> out=new ArrayList<>();if(s.turn==null)return out;
        char[] b=s.board;Side enemy=other(s.turn);
        for(int a=0;a<64;a++){
            if(!owns(b[a],s.turn))continue;char p=Character.toLowerCase(b[a]);
            int r=a/8,c=a%8;
            if(p=='p'){
                int dr=s.turn==Side.WHITE?-1:1,nr=r+dr;
                if(!inside(nr,c))continue;int z=nr*8+c;
                if(b[z]=='.'){pawnMove(out,s,a,z,false);
                    if(r==(s.turn==Side.WHITE?6:1)&&b[(r+2*dr)*8+c]=='.')pawnMove(out,s,a,(r+2*dr)*8+c,false);}
                for(int dc:new int[]{-1,1})if(inside(nr,c+dc)){
                    z=nr*8+c+dc;
                    if(owns(b[z],enemy)&&Character.toLowerCase(b[z])!='k')pawnMove(out,s,a,z,false);
                    else if(z==s.ep&&b[z]=='.'&&b[r*8+c+dc]==(s.turn==Side.WHITE?'p':'P'))pawnMove(out,s,a,z,true);
                }
            }else{
                for(int z=0;z<64;z++)if(!owns(b[z],s.turn)&&Character.toLowerCase(b[z])!='k'&&attacks(b,a,z))add(out,s,a,z,(char)0,false,false);
                int home=s.turn==Side.WHITE?60:4, shortBit=s.turn==Side.WHITE?WK:BK,longBit=s.turn==Side.WHITE?WQ:BQ;
                char rook=s.turn==Side.WHITE?'R':'r';
                if(p=='k'&&a==home&&safe(b,s.turn)){
                    if((s.rights&shortBit)!=0&&b[a+3]==rook&&b[a+1]=='.'&&b[a+2]=='.'&&!attacked(b,a+1,enemy))add(out,s,a,a+2,(char)0,false,true);
                    if((s.rights&longBit)!=0&&b[a-4]==rook&&b[a-1]=='.'&&b[a-2]=='.'&&b[a-3]=='.'&&!attacked(b,a-1,enemy))add(out,s,a,a-2,(char)0,false,true);
                }
            }
        }
        return out;
    }
    // Never repair a changed occupancy or colour by guessing. Allow only a small
    // number of same-colour type confusions; changed squares must still fit a legal move.
    private static int cost(char[] expected,char[] seen){
        int n=0;for(int i=0;i<64;i++){char a=expected[i],b=seen[i];if(a==b)continue;
            if(a=='.'||b=='.'||Character.isUpperCase(a)!=Character.isUpperCase(b))return 99;
            n++;if(n>2)return 99;
        }return n;
    }
    private static State withTurn(State s,Side t){return new State(s.board,t,s.rights,s.ep,s.half,s.full);}
    private static boolean same(State a,State b){return a.turn==b.turn&&a.rights==b.rights&&a.ep==b.ep&&Arrays.equals(a.board,b.board);}
    public static boolean same(Match a,Match b){return a!=null&&b!=null&&a.plies==b.plies&&same(a.state,b.state);}
    public static Match match(State prior,char[][] observed,Side view){
        char[] seen=flatten(observed,view);
        int stay=cost(prior.board,seen);
        if(stay<=2)return new Match(prior,0,stay);
        List<State> first=new ArrayList<>();
        if(prior.turn==null){first.addAll(legal(withTurn(prior,Side.WHITE)));first.addAll(legal(withTurn(prior,Side.BLACK)));}
        else first.addAll(legal(prior));
        State best=null;int score=3;boolean tie=false;
        for(State s:first){int c=cost(s.board,seen);if(c<score){score=c;best=s;tie=false;}else if(c==score&&best!=null&&!same(best,s))tie=true;}
        if(best!=null)return tie?null:new Match(best,1,score);
        // A fast computer reply may arrive before the intermediate image is sampled.
        // Only accept a unique final position, and do not invent missing move history.
        if(prior.turn==null)return null;
        score=2;tie=false;
        for(State a:first)for(State s:legal(a)){int c=cost(s.board,seen);if(c<score){score=c;best=s;tie=false;}else if(c==score&&best!=null&&!same(best,s))tie=true;}
        return best==null||tie?null:new Match(best,2,score);
    }
}
