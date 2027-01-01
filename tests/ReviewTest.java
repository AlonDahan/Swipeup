package app.swipeup;
public class ReviewTest {
    static int checks;
    static void check(boolean ok){
        if(!ok)throw new AssertionError("Review check "+checks);
        checks++;
    }
    public static void main(String[] args){
        java.util.TreeSet<String> months=new java.util.TreeSet<>();
        check(Review.adjacent(months,"",false)==null);
        check(Review.adjacent(months,"",true)==null);
        months.add("2018-04");
        check(Review.adjacent(months,"2018-04",true)==null);
        check(Review.adjacent(months,"2018-04",false)==null);
        java.util.Collections.addAll(months,"2018-05","2019-01","2018-12");
        check("2018-05".equals(Review.adjacent(months,"2018-04",true)));
        check("2018-04".equals(Review.adjacent(months,"2018-05",false)));
        check("2018-12".equals(Review.adjacent(months,"2018-05",true)));
        check("2019-01".equals(Review.adjacent(months,"2018-12",true)));
        check("2018-12".equals(Review.adjacent(months,"2019-01",false)));
        check(Review.adjacent(months,"2019-01",true)==null);
        check(Review.adjacent(months,"2018-04",false)==null);
        check(Review.FIRST_GOAL==6);
        check(Review.nextGoal(6,null)==21);
        // Both endpoints and repeated gaps are valid. No precomputed sequence.
        for(int value=0;value<10;value++){
            final int draw=value;
            java.util.Random rng=new java.util.Random(){
                private static final long serialVersionUID=1L;
                public int nextInt(int bound){check(bound==10);return draw;}
            };
            int target=Review.nextGoal(21,rng);
            check(target==27+draw);
            check(Review.nextGoal(target,rng)==target+6+draw);
        }
        check(Review.nextGoal(Integer.MAX_VALUE-1,new java.util.Random())==Integer.MAX_VALUE);
        check(Review.markDelta(true,false,Review.NEW,Review.LEFT)==1);
        check(Review.markDelta(true,false,Review.LEFT,Review.LEFT)==0);
        check(Review.markDelta(true,false,Review.LEFT,Review.NEW)==-1);
        check(Review.markDelta(true,false,Review.LEFT,Review.RIGHT)==-1);
        check(Review.markDelta(true,false,Review.NEW,Review.RIGHT)==0);
        check(Review.markDelta(false,false,Review.NEW,Review.LEFT)==0);
        check(Review.markDelta(true,true,Review.NEW,Review.LEFT)==0);
        check(Review.markDelta(true,true,Review.LEFT,Review.NEW)==0);
        String history="legacy";
        for(int i=0;i<28;i++)history=Review.push(history,"file"+i);
        String[] keys=history.split("\n");
        check(keys.length==20);
        for(int i=0;i<20;i++)check(keys[i].equals("file"+(27-i)));
        check(Review.push(history,"file9").split("\n").length==20);
        for(String key:keys)history=Review.forget(history,key);
        check(history.isEmpty());
        check(Review.unfinished(months,"2018-04").equals("2018-05"));
        check(Review.unfinished(months,"2019-01").equals("2018-12"));
        java.util.TreeSet<String> queue=new java.util.TreeSet<>();
        java.util.Collections.addAll(queue,"2023-08","2023-10","2024-01");
        check(Review.endMonth(queue,months,true).equals("2023-08"));
        check(Review.endMonth(queue,months,false).equals("2024-01"));
        check(Review.unfinished(queue,"2023-09").equals("2023-10"));
        queue.remove("2023-10");
        check(Review.unfinished(queue,"2023-10").equals("2024-01"));
        queue.remove("2024-01");
        check(Review.unfinished(queue,"2024-01").equals("2023-08"));
        queue.clear();
        check(Review.endMonth(queue,months,true).equals("2018-04"));
        check(Review.endMonth(queue,months,false).equals("2019-01"));
        check(Review.endMonth(queue,queue,true)==null);
        check(Review.unfinished(queue,"2023-08")==null);
        for(int i=0;i<=3;i++)for(int j=0;j<=3;j++){
            check(Review.conflict(i,j)==(i==1 && j==2));
            check(Review.portable(i,j)==((i==2||i==0) && j<3 && (i+j)>0));
        }
        check(!Review.fits(100,101));
        check(!Review.fits(1024L*1024,1));
        check(Review.fits(20L*1024*1024,1024*1024));
        check(Review.burst(20000,10000));
        check(!Review.burst(20001,10000));
        check(!Review.burst(0,0));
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
