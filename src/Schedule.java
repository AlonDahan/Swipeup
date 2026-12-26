package app.swipeup;
import java.time.*;
import java.time.temporal.TemporalAdjusters;

class Schedule {
    static ZonedDateTime next(ZonedDateTime now) {
        ZonedDateTime t = now.with(TemporalAdjusters.lastDayOfMonth())
            .with(LocalTime.of(19,0));
        return t.isAfter(now) ? t : t.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth());
    }
}
