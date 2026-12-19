package com.linepaste.android;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto sentence splitting for 《星布谷地》's 50-Han-character speech limit.
 *
 * Rules (as requested):
 *  - A line with more than 50 Han characters is split into several queue entries, each with
 *    at most 50 Han characters.
 *  - Primary split points: 。 ？ ！ ；  (found anywhere, including inside brackets / backticks /
 *    quotes — they are NOT protected from splitting).
 *  - Only when a piece over 50 Han has no primary punctuation at all (or a single sentence is
 *    itself over 50 Han) is it split further at the secondary points: ， —
 *  - If even that is not enough (no punctuation at all), it is hard-cut at 50 Han characters.
 */
final class AutoSplitter {
    static final int MAX_HAN = 50;
    private static final String PRIMARY = "。？！；";
    private static final String SECONDARY = "，—";
    /** Closing marks that stay attached to the sentence that ends before them. */
    private static final String CLOSERS = "」』”’）)】》〉\"'";

    private AutoSplitter() {}

    static boolean isHan(int cp) {
        return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN;
    }

    static int hanCount(String s) {
        if (s == null) return 0;
        int n = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (isHan(cp)) n++;
            i += Character.charCount(cp);
        }
        return n;
    }

    /** Expand raw queue lines: lines over 50 Han become multiple entries; others stay untouched. */
    static String[] expand(String[] raw) {
        List<String> out = new ArrayList<>();
        if (raw != null) {
            for (String line : raw) {
                if (line == null || line.trim().length() == 0) continue;
                splitOne(line, out);
            }
        }
        return out.toArray(new String[0]);
    }

    private static void splitOne(String line, List<String> out) {
        if (hanCount(line) <= MAX_HAN) {
            out.add(line);
            return;
        }
        List<String> sentences = splitAfter(line, PRIMARY);

        // Break any single sentence that is still over 50 Han using secondary punctuation.
        List<String> units = new ArrayList<>();
        for (String s : sentences) {
            if (hanCount(s) <= MAX_HAN) units.add(s);
            else units.addAll(splitSecondary(s));
        }
        // Greedily pack adjacent units into chunks of <= 50 Han.
        appendPacked(units, out);
    }

    private static void appendPacked(List<String> units, List<String> out) {
        StringBuilder cur = new StringBuilder();
        int curHan = 0;
        for (String u : units) {
            if (u.length() == 0) continue;
            int h = hanCount(u);
            if (cur.length() == 0) {
                cur.append(u);
                curHan = h;
            } else if (curHan + h <= MAX_HAN) {
                cur.append(u);
                curHan += h;
            } else {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(u);
                curHan = h;
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
    }

    /** Split at secondary punctuation ， — ; pieces still over 50 Han are hard-cut. */
    private static List<String> splitSecondary(String s) {
        List<String> parts = splitAfter(s, SECONDARY);
        List<String> units = new ArrayList<>();
        for (String p : parts) {
            if (hanCount(p) <= MAX_HAN) units.add(p);
            else units.addAll(hardCut(p));
        }
        List<String> chunks = new ArrayList<>();
        appendPacked(units, chunks);
        return chunks;
    }

    /**
     * Cut a string after every character that is in {@code delims}. Runs of delimiters and any
     * following closing marks (」』”’）等) stay with the sentence they close.
     */
    private static List<String> splitAfter(String s, String delims) {
        List<String> res = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            int len = Character.charCount(cp);
            cur.append(s, i, i + len);
            i += len;
            if (delims.indexOf(cp) >= 0) {
                // absorb repeated delimiters (e.g. ？！ / ——) and closing quotes/brackets
                while (i < s.length()) {
                    int c2 = s.codePointAt(i);
                    int l2 = Character.charCount(c2);
                    if (delims.indexOf(c2) >= 0 || CLOSERS.indexOf(c2) >= 0
                            || c2 == '!' || c2 == '?' || c2 == '"') {
                        cur.append(s, i, i + l2);
                        i += l2;
                    } else {
                        break;
                    }
                }
                res.add(cur.toString());
                cur.setLength(0);
            }
        }
        if (cur.length() > 0) res.add(cur.toString());
        return res;
    }

    /** Last resort: cut into pieces of exactly MAX_HAN Han (trailing punctuation goes with the cut). */
    private static List<String> hardCut(String s) {
        List<String> res = new ArrayList<>();
        int start = 0;
        int han = 0;
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            int len = Character.charCount(cp);
            if (isHan(cp)) {
                han++;
            }
            i += len;
            if (han >= MAX_HAN) {
                // include following punctuation / closing marks, stop before the next Han char
                while (i < s.length()) {
                    int c2 = s.codePointAt(i);
                    if (isHan(c2)) break;
                    i += Character.charCount(c2);
                }
                res.add(s.substring(start, i));
                start = i;
                han = 0;
            }
        }
        if (start < s.length()) res.add(s.substring(start));
        return res;
    }
}