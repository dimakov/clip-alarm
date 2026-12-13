package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

public class SumChallengeTest {
    @Test
    public void numbersStayInRangeAndAreNeverRound() {
        Random random = new Random(42);
        for (int i = 0; i < 10_000; i++) {
            SumChallenge sum = SumChallenge.random(random);
            for (int n : new int[] {sum.first, sum.second}) {
                assertTrue(n >= SumChallenge.LEAST && n <= SumChallenge.MOST);
                assertNotEquals(0, n % 10);
            }
        }
    }

    @Test
    public void checksTheTypedAnswer() {
        SumChallenge sum = new SumChallenge(37, 48);
        assertEquals(85, sum.answer());
        assertEquals(2, sum.digits());
        assertTrue(sum.isAnswer("85"));
        assertFalse(sum.isAnswer("58"));
        assertFalse(sum.isAnswer("085"));
        assertFalse(sum.isAnswer(""));
    }

    @Test
    public void threeDigitAnswers() {
        SumChallenge sum = new SumChallenge(89, 88);
        assertEquals(3, sum.digits());
        assertTrue(sum.isAnswer(new StringBuilder("177")));
        assertFalse(sum.isAnswer("17"));
    }
}
