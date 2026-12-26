package app.swipeup;
import java.time.*;
public class ScheduleTest {
    public static void main(String[] args) {
        int checks=0;
        for(String zone:new String[]{"Asia/Jerusalem","America/New_York","UTC"}) {
            for(int i=0;i<120;i++) {
                YearMonth month=YearMonth.of(2024,1).plusMonths(i);
                ZonedDateTime due=month.atEndOfMonth().atTime(19,0).atZone(ZoneId.of(zone));
                ZonedDateTime next=month.plusMonths(1).atEndOfMonth().atTime(19,0).atZone(ZoneId.of(zone));
                if(!Schedule.next(due.minusSeconds(1)).equals(due) ||
                   !Schedule.next(due).equals(next) ||
                   !Schedule.next(due.plusSeconds(1)).equals(next))throw new AssertionError(due);
                checks+=3;
            }
        }
        System.out.println(checks+" scheduling checks passed");
    }
}
