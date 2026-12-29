// SPDX-License-Identifier: GPL-3.0-only
import helium314.keyboard.latin.suggestions.HebrewCorrectionPolicy;

/** Standalone executable regression suite, no Android or Gradle required. */
public final class HebrewCorrectionPolicyTest {
    private static int tested;
    private static void expect(String typed, String suggestion, String layout, boolean expected) {
        tested++;
        boolean actual = HebrewCorrectionPolicy.allowUnknownCorrection(typed, suggestion, layout);
        if (actual != expected) throw new AssertionError(typed + " -> " + suggestion + " expected " + expected);
    }
    public static void main(String[] args) {
        String layout = "hebrew";
        expect("שלומ", "שלום",layout,true);
        expect("מלכ", "מלך",layout,true);
        expect("רוצם", "רוצמ",layout,true);
        expect("רוצת", "רוצה",layout,false); // far keys: native rank alone is not enough
        expect("רוצנ", "רוצה",layout,true); // adjacent bottom row
        expect("אניי", "אני",layout,true);
        expect("רצה", "רוצה",layout,true);
        expect("שלםו", "שלום",layout,true);
        expect("יצה", "רוצה",layout,false); // two edits
        expect("כא", "כה",layout,false); // short tokens protected
        expect("שלום", "שלום",layout,false);
        expect("כתובת@א", "כתובת",layout,false);
        expect("test", "שלום",layout,false);
        expect("שלו1", "שלום",layout,false);
        expect("א", "א",layout,false);
        expect("רוצת", "רוצה","custom",true);
        expect("רוצת", "רוצה","hebrew_1452_2",false);
        System.out.println("PASS: " + tested + " Hebrew correction-policy cases");
    }
}
