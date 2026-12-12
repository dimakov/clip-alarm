package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TypedNumberTest {
    // Hours of a 24-hour clock, hours of a 12-hour clock, minutes.
    private static final int[] H24 = {0, 23};
    private static final int[] H12 = {1, 12};
    private static final int[] MIN = {0, 59};

    private static boolean allowed(String s, int[] r) {
        return TypedNumber.allowed(s, r[0], r[1]);
    }

    private static boolean complete(String s, int[] r) {
        return TypedNumber.complete(s, r[0], r[1]);
    }

    private static int value(String s, int[] r) {
        return TypedNumber.value(s, r[0], r[1]);
    }

    @Test
    public void takesNumbersInRangeAndTheirFirstDigits() {
        assertTrue(allowed("", H24));
        assertTrue(allowed("7", H24));
        assertTrue(allowed("07", H24));
        assertTrue(allowed("23", H24));
        assertFalse(allowed("24", H24));
        assertTrue(allowed("0", H12)); // on the way to "07"
        assertTrue(allowed("12", H12));
        assertFalse(allowed("00", H12));
        assertFalse(allowed("13", H12));
        assertTrue(allowed("59", MIN));
        assertFalse(allowed("60", MIN));
        assertFalse(allowed("75", MIN));
    }

    @Test
    public void refusesWhatIsNotTwoDigits() {
        assertFalse(allowed("123", MIN));
        assertFalse(allowed("-1", MIN));
        assertFalse(allowed("1a", MIN));
        assertFalse(allowed(" 7", MIN));
    }

    @Test
    public void valueIsTheNumberWhenInRange() {
        assertEquals(7, value("07", H24));
        assertEquals(0, value("0", H24));
        assertEquals(-1, value("0", H12));
        assertEquals(12, value("12", H12));
        assertEquals(-1, value("", MIN));
        assertEquals(45, value("45", MIN));
        assertEquals(7, value("\u0660\u0667", H24)); // Arabic-Indic "07"
    }

    @Test
    public void completeWhenNoDigitCanFollow() {
        assertFalse(complete("2", H24)); // 20 to 23 may follow
        assertTrue(complete("3", H24));
        assertTrue(complete("07", H24));
        assertFalse(complete("1", H12)); // 10 to 12 may follow
        assertTrue(complete("2", H12));
        assertFalse(complete("0", H12)); // not an hour yet
        assertFalse(complete("5", MIN));
        assertTrue(complete("6", MIN));
        assertTrue(complete("00", MIN));
        assertFalse(complete("", MIN));
    }
}
