// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.suggestions;

/**
 * A conservative gate on native auto-correction, not a second suggestion engine.
 * Existing native dictionary/context/proximity scoring still chooses suggestions.
 * Only apply to Hebrew letters; leave shortcuts and mixed scripts to existing logic.
 */
public final class HebrewCorrectionPolicy {
    private HebrewCorrectionPolicy() {}

    private static final String[] STANDARD = {"'-קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ"};
    private static final String[] ALT = {"ץןקראטותםפ", "שדגכעיחלךף", "זסבהנמצ"};
    private static final String MEDIAL = "כמנפצ";
    private static final String FINAL = "ךםןףץ";

    public static boolean isPlainHebrew(String word) {
        if (word == null || word.isEmpty()) return false;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c < 'א' || c > 'ת') return false;
        }
        return true;
    }

    private static boolean finalFormPair(char a, char b) {
        int medial = MEDIAL.indexOf(a);
        int end = FINAL.indexOf(a);
        return (medial >= 0 && FINAL.charAt(medial) == b)
                || (end >= 0 && MEDIAL.charAt(end) == b);
    }

    private static int locate(String[] rows, char c) {
        for (int row = 0; row < rows.length; row++) {
            int col = rows[row].indexOf(c);
            if (col >= 0) return row * 16 + col;
        }
        return -1;
    }

    private static boolean adjacent(char a, char b, String layoutName) {
        String[] rows;
        if ("hebrew".equals(layoutName)) rows = STANDARD;
        else if ("hebrew_1452_2".equals(layoutName)) rows = ALT;
        else return true; // custom layouts: trust native physical proximity score
        int p = locate(rows, a), q = locate(rows, b);
        return p >= 0 && q >= 0
                && Math.abs(p / 16 - q / 16) <= 1
                && Math.abs(p % 16 - q % 16) <= 1;
    }

    private static boolean oneInsertionOrDeletion(String shorter, String longer) {
        if (longer.length() != shorter.length() + 1) return false;
        int i = 0, j = 0, skipped = 0;
        while (i < shorter.length() && j < longer.length()) {
            if (shorter.charAt(i) == longer.charAt(j)) { i++; j++; }
            else if (++skipped > 1) return false;
            else j++;
        }
        return true;
    }

    /**
     * True only for a plausible single edit on an unknown Hebrew word.
     * Known words, nicknames learned in the local dictionary, and more extensive
     * changes stay user-selectable suggestions rather than forced corrections.
     * Native confidence must ALSO accept the correction before this gate is used.
     */
    public static boolean allowUnknownCorrection(String typed, String suggested, String layoutName) {
        if (!isPlainHebrew(typed) || !isPlainHebrew(suggested)
                || typed.length() < 2 || suggested.length() < 2 || typed.equals(suggested)) return false;
        int n = typed.length(), m = suggested.length();
        if (n != m) {
            return Math.min(n, m) >= 3 && (n < m
                    ? oneInsertionOrDeletion(typed, suggested) : oneInsertionOrDeletion(suggested, typed));
        }
        int first = -1, second = -1;
        for (int i = 0; i < n; i++) {
            if (typed.charAt(i) == suggested.charAt(i)) continue;
            if (first < 0) first = i;
            else if (second < 0) second = i;
            else return false;
        }
        if (first < 0) return false;
        if (second < 0) {
            char a = typed.charAt(first), b = suggested.charAt(first);
            return finalFormPair(a,b) || (n >= 3 && adjacent(a,b,layoutName));
        }
        return n >= 3 && second == first + 1
                && typed.charAt(first) == suggested.charAt(second)
                && typed.charAt(second) == suggested.charAt(first);
    }
}
