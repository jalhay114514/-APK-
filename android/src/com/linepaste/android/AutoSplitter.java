package com.linepaste.android;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto splitting for 《星布谷地》's 50-character speech limit.
 *
 * HARD RULE: every produced queue entry is at most 50 characters long, counting EVERYTHING
 * (Han characters + punctuation + Latin letters + digits + spaces). This guarantees no chunk
 * can be rejected by the game's limit.
 *
 * How a long line (>50 chars) is split:
 *  1. Primary split points: 。 ？ ！ ； anywhere (also inside brackets / quotes / backticks).
 *     Consecutive delimiters and trailing closing marks (」』”’）等) stay with the sentence.
 *  2. If a sentence is still over 50 chars (no sentence-ending punctuation inside it, or the
 *     sentence itself is too long), split it further at secondary points: ， — 、 (顿号也参与，
 *     so long enumerations full of 、 get broken up too).
 *  3. If a piece still exceeds 50 chars (no punctuation at all), hard-cut every 50 characters.
 *  4. Resulting small pieces are packed greedily back together while <= 50 chars, so entries
 *     are as full as possible without ever exceeding 50.
 */
final class AutoSplitter {
    static final int MAX_LEN = 50;
    private static final String PRIMARY = "。？！；";
    private static final String SECONDARY = "，—、";
    /** Closing marks that stay attached to the sentence that ends before them. */
    private static final String CLOSERS = "」』”’）)】》〉\"'";

    private AutoSplitter() {}

    /** Length as the user sees it: every code point counts (汉字、标点、数字、字母、空格). */
    static int len(String s) {
        if (s == null) return 0;
        return s.codePointCount(0, s.length());
    }

    /** Expand raw queue lines: lines over 50 chars become multiple entries, each <= 50 chars. */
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
        if (len(line) <= MAX_LEN) {
            out.add(line);
            return;
        }
        List<String> sentences = splitAfter(line, PRIMARY);

        // Break any single sentence that is still over 50 chars using secondary punctuation.
        List<String> units = new ArrayList<>();
        for (String s : sentences) {
            if (len(s) <= MAX_LEN) units.add(s);
            else units.addAll(splitSecondary(s));
        }
        // Greedily pack adjacent units into chunks of <= 50 chars.
        appendPacked(units, out);
    }

    private static void appendPacked(List<String> units, List<String> out) {
        StringBuilder cur = new StringBuilder();
        int curLen = 0;
        for (String u : units) {
            if (u.length() == 0) continue;
            int l = len(u);
            if (cur.length() == 0) {
                cur.append(u);
                curLen = l;
            } else if (curLen + l <= MAX_LEN) {
                cur.append(u);
                curLen += l;
            } else {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(u);
                curLen = l;
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
    }

    /** Split at secondary punctuation ， — 、 ; pieces still over 50 chars are hard-cut. */
    private static List<String> splitSecondary(String s) {
        List<String> parts = splitAfter(s, SECONDARY);
        List<String> units = new ArrayList<>();
        for (String p : parts) {
            if (len(p) <= MAX_LEN) units.add(p);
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
            int l = Character.charCount(cp);
            cur.append(s, i, i + l);
            i += l;
            if (delims.indexOf(cp) >= 0) {
                // absorb repeated delimiters (e.g. ？！ / ——) and closing quotes/brackets
                while (i < s.length()) {
                    int c2 = s.codePointAt(i);
                    int l2 = Character.charCount(c2);
                    if (delims.indexOf(c2) >= 0 || CLOSERS.indexOf(c2) >= 0
                            || c2 == '!' || c2 == '?') {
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

    /** Last resort: cut into pieces of at most MAX_LEN characters (never splits a surrogate pair). */
    private static List<String> hardCut(String s) {
        List<String> res = new ArrayList<>();
        int start = 0;
        int n = s.length();
        while (start < n) {
            int end = s.offsetByCodePoints(start, Math.min(MAX_LEN, s.codePointCount(start, n)));
            res.add(s.substring(start, end));
            start = end;
        }
        return res;
    }
}