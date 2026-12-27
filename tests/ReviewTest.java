package app.swipeup;
public class ReviewTest {
    static int checks;
    static void check(boolean ok){
        if(!ok)throw new AssertionError("Review check "+checks);
        checks++;
    }
    public static void main(String[] args){
        for(int width:new int[]{320,720,1080,1440}){
            for(int dir:new int[]{-1,1}){
                check(Review.release(dir*.99f*width,width,false)==Review.NEW);
                check(Review.release(dir*.17f*width,width,true)==0);
                check(Review.release(dir*.31f*width,width,true)==0);
                check(Review.release(dir*.8f*width,width,false)==0);
                check(Review.release(dir*.4f*width,width,true)==(dir>0?2:1));
            }
        }
        check(Review.key("photo",false).equals("photo"));
        check(!Review.key("photo",true).equals("photo"));
        check(!Review.last(true).equals(Review.last(false)));
        check(Review.pending(false)==Review.RIGHT);
        check(Review.pending(true)==Review.LEFT);
        for(int decision=0;decision<=3;decision++){
            check(Review.priority(true,0)>Review.priority(false,decision));
            if(decision!=0)check(Review.priority(false,decision)>Review.priority(false,0));
        }
        for(int flags=0;flags<16;flags++){
            boolean eligible=Review.canOfferCleanup((flags&1)!=0,(flags&2)!=0,(flags&4)!=0,(flags&8)!=0);
            check(eligible==(flags==13));
        }
        System.out.println(checks+" review checks passed");
    }
}
