package app.dingen.android.ui

import app.dingen.core.Dates
import app.dingen.core.Dayparts
import app.dingen.core.TodayRules
import app.dingen.core.When

/**
 * The choices of the When sheet (entities.md 6.2), as in the web app: Today
 * and This Evening are two choices for the same day; under a later date one
 * switch plans the task for that evening. Pure, so it can be tested.
 */
object WhenChoices {
    enum class Key { INBOX, TODAY, EVENING, TOMORROW, NEXT_WEEK, ANYTIME, SOMEDAY }

    data class Choice(
        val key: Key,
        /** `inbox`, `anytime`, `someday`, or null with a [date]. */
        val kind: String?,
        val date: String?,
        /** The daypart the choice writes: `evening` or null. A later date keeps the task's own evening. */
        val daypart: String?,
        val active: Boolean,
        /** A later date keeps the sheet open, so Evening can follow; the rest closes it. */
        val close: Boolean,
    )

    /** The choices in order. A project has no Inbox and no evening. */
    fun of(current: When, daypart: String?, today: String, forProject: Boolean): List<Choice> {
        val date = (current as? When.OnDate)?.date
        val isToday = date != null && date <= today
        val evening = if (forProject) null else Dayparts.eveningOnly(daypart)
        fun plain(key: Key, kind: String, active: Boolean) = Choice(key, kind, null, null, active, true)
        fun later(key: Key, day: String) = Choice(key, null, day, evening, date == day, forProject)
        return buildList {
            if (!forProject) add(plain(Key.INBOX, "inbox", current == When.Inbox))
            add(Choice(Key.TODAY, null, today, null, isToday && evening == null, true))
            if (!forProject) add(Choice(Key.EVENING, null, today, Dayparts.EVENING, isToday && evening != null, true))
            add(later(Key.TOMORROW, Dates.addDays(today, 1)))
            add(later(Key.NEXT_WEEK, TodayRules.nextWeek(today)))
            add(plain(Key.ANYTIME, "anytime", current == When.Anytime))
            add(plain(Key.SOMEDAY, "someday", current == When.Someday))
        }
    }

    /**
     * A date from the calendar: today (or earlier) is plain Today and closes;
     * a later date keeps the evening and leaves the sheet open for the switch.
     */
    fun picked(date: String, daypart: String?, today: String, forProject: Boolean): Choice {
        val later = date > today
        val evening = if (forProject || !later) null else Dayparts.eveningOnly(daypart)
        return Choice(Key.TODAY, null, date, evening, true, forProject || !later)
    }

    /** Whether the Evening switch shows: a task on a later date. */
    fun showsEveningSwitch(current: When, today: String, forProject: Boolean): Boolean =
        !forProject && (current as? When.OnDate)?.date?.let { it > today } == true
}
