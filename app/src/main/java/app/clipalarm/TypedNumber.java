package app.clipalarm;

/**
 * A clock number (an hour or a minute) as it is typed, digit by digit: which keys to take, what
 * the digits so far mean, and when no further digit can follow.
 */
final class TypedNumber {
    private TypedNumber() {}

    /**
     * Whether {@code typed} can stand in a box for numbers from {@code min} to {@code max}: empty,
     * a number in range, or one digit that a second digit can still make one ("0" for "07").
     */
    static boolean allowed(CharSequence typed, int min, int max) {
        if (typed.length() == 0) return true;
        if (!digits(typed)) return false;
        if (value(typed, min, max) >= 0) return true;
        return typed.length() == 1 && canGrow(typed, min, max);
    }

    /** The number typed, or -1 when it is not one from {@code min} to {@code max} (yet). */
    static int value(CharSequence typed, int min, int max) {
        if (typed.length() == 0 || !digits(typed)) return -1;
        int v = Integer.parseInt(typed.toString());
        return v >= min && v <= max ? v : -1;
    }

    /**
     * Whether no further digit can follow: two digits, or one that no second digit keeps in range
     * ("3" for an hour of a 24-hour clock, "6" for a minute).
     */
    static boolean complete(CharSequence typed, int min, int max) {
        if (value(typed, min, max) < 0) return false;
        return typed.length() >= 2 || !canGrow(typed, min, max);
    }

    private static boolean canGrow(CharSequence oneDigit, int min, int max) {
        int first = Character.digit(oneDigit.charAt(0), 10);
        for (int second = 0; second <= 9; second++) {
            int v = first * 10 + second;
            if (v >= min && v <= max) return true;
        }
        return false;
    }

    private static boolean digits(CharSequence s) {
        if (s.length() > 2) return false;
        for (int i = 0; i < s.length(); i++) {
            // Any script's digits: the boxes show the phone's own ("٠٧" in Arabic).
            if (Character.digit(s.charAt(i), 10) < 0) return false;
        }
        return true;
    }
}
