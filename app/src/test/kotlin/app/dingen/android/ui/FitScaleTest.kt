package app.dingen.android.ui

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.assertEquals
import org.junit.Test

/** The date picker (360 x 568 dp) scaled to fit a narrow phone; values in dp at density 1. */
class FitScaleTest {
    @Test
    fun aWidePhoneKeepsItsSize() {
        assertEquals(1f, fitScale(360, 568, 411, 800), 0f)
    }

    @Test
    fun theJellyStarShrinksItToItsWidthOrHeight() {
        // 320 dp wide less 12 dp margin each side; about 497 dp high less the margins.
        assertEquals(296f / 360f, fitScale(360, 520, 296, 800), 0.0001f)
        // Landscape or a short window: the height is the limit.
        assertEquals(473f / 568f, fitScale(360, 568, 340, 473), 0.0001f)
    }

    @Test
    fun neverLargerAndNoRoomLimitIsNoLimit() {
        assertEquals(1f, fitScale(200, 200, 1000, 1000), 0f)
        assertEquals(1f, fitScale(360, 568, Constraints.Infinity, Constraints.Infinity), 0f)
        assertEquals(1f, fitScale(0, 0, 100, 100), 0f)
    }
}
