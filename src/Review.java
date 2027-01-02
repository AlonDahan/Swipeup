package app.swipeup;
import java.util.*;

/** Persisted backup values are compatible with the original Swipeup builds. */
final class Review {
    static final int NEW=0, LEFT=1, RIGHT=2, EXPORTED=3;
    static final int FIRST_GOAL=6, LIMIT=500;
    static boolean canMark(int pending,int before){
        return pending<LIMIT || before==LEFT;
    }
    static int tier(int count){
        return count>=500?3:count>=300?2:count>=150?1:0;
    }
    // Called once per completed goal. Both endpoints are included.
    static int nextGoal(int reached,Random random){
        int step;
        if(reached==FIRST_GOAL)step=15;
        else if(reached<150)step=6+random.nextInt(10);
        else if(reached<300)step=15+random.nextInt(16);
        else step=30+random.nextInt(21);
        return (int)Math.min(LIMIT,(long)reached+step);
    }
    // Credit a committed Organize mark, and reverse it if the choice changes.
    static int markDelta(boolean organize,boolean video,int before,int after){
        if(!organize||video)return 0;
        return (after==LEFT?1:0)-(before==LEFT?1:0);
    }
    static final String CLEANUP="deleteOriginalsAfterCopy";
    static boolean canOfferCleanup(boolean enabled,boolean video,boolean copied,boolean verified){
        return enabled && !video && copied && verified;
    }
    static String key(String id, boolean organize) { return organize ? "organize:"+id : id; }
    static String last(boolean organize) { return key("last",organize); }
    static int pending(boolean organize) { return organize ? LEFT : RIGHT; }

    // Library month keys are ISO year-month strings, independent of UI locale.
    static String adjacent(java.util.NavigableSet<String> months,String current,boolean newer){
        return newer ? months.higher(current) : months.lower(current);
    }

    static String endMonth(NavigableSet<String> open,NavigableSet<String> months,boolean oldest){
        NavigableSet<String> choices=open.isEmpty()?months:open;
        if(choices.isEmpty())return null;
        return oldest?choices.first():choices.last();
    }

    static boolean conflict(int organize,int backup){
        return organize==LEFT && backup==RIGHT;
    }
    static String push(String history,String key){
        LinkedHashSet<String> keys=new LinkedHashSet<>();
        keys.add(key);
        for(String old:history.split("\n")){
            if(keys.size()==20)break;
            if(!old.isEmpty())keys.add(old);
        }
        return String.join("\n",keys);
    }
    static String forget(String history,String key){
        List<String> keys=new ArrayList<>(Arrays.asList(history.split("\n")));
        keys.remove(key);
        return String.join("\n",keys);
    }
    static String unfinished(NavigableSet<String> open,String month){
        String next=open.higher(month);
        return next==null?open.lower(month):next;
    }
    static boolean fits(long available,long bytes){
        return bytes>=0 && available>=bytes && available-bytes>=16L*1024*1024;
    }
    static boolean portable(int sort,int backup){
        return (sort==RIGHT||sort==NEW) && (backup==LEFT||backup==RIGHT||backup==NEW)
            && (sort!=NEW||backup!=NEW);
    }
    static boolean burst(long anchor,long other){
        return anchor>0 && other>0 && Math.abs(anchor-other)<=10000;
    }

    static int release(float dx, int width, boolean released) {
        if (!released || width<=0 || Math.abs(dx)<width*.32f) return NEW;
        return dx<0 ? LEFT : RIGHT;
    }
    // Choose a single representative of identical bytes. Existing decisions win.
    static int priority(boolean inFolder,int decision) {
        if(inFolder)return 4;
        if(decision==EXPORTED)return 3;
        if(decision==RIGHT)return 2;
        return decision==LEFT?1:0;
    }
}
