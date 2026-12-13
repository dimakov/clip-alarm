package app.clipalarm;

import java.util.Random;

/**
 * The sum a "solve a sum to stop" alarm asks for: two numbers from 12 to 89, neither a
 * multiple of ten, so it takes a moment of being awake. Typing as many digits as the answer
 * has checks it.
 */
final class SumChallenge {
    static final int LEAST = 12;
    static final int MOST = 89;

    final int first;
    final int second;

    SumChallenge(int first, int second) {
        this.first = first;
        this.second = second;
    }

    static SumChallenge random(Random random) {
        return new SumChallenge(operand(random), operand(random));
    }

    private static int operand(Random random) {
        while (true) {
            int n = LEAST + random.nextInt(MOST - LEAST + 1);
            if (n % 10 != 0) return n;
        }
    }

    int answer() {
        return first + second;
    }

    /** How many digits the answer has: once that many are typed, they are checked. */
    int digits() {
        return Integer.toString(answer()).length();
    }

    boolean isAnswer(CharSequence typed) {
        return Integer.toString(answer()).contentEquals(typed);
    }
}
