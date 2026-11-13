package com.goldparser.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * An immutable set of UTF-16 code units stored as sorted, non-overlapping, non-adjacent ranges.
 *
 * @param ranges normalised ranges (the canonical constructor sorts and merges its input)
 */
public record CharSet(List<Range> ranges) {

    /** Highest code unit supported by the GOLD engines (Basic Multilingual Plane). */
    public static final int MAX_CHAR = 0xFFFF;

    /**
     * An inclusive range of code units.
     *
     * @param lo first code unit
     * @param hi last code unit
     */
    public record Range(int lo, int hi) {
        public Range {
            if (lo < 0 || hi > MAX_CHAR || lo > hi) {
                throw new IllegalArgumentException("Invalid range " + lo + ".." + hi);
            }
        }
    }

    public CharSet {
        List<Range> sorted = new ArrayList<>(ranges);
        sorted.sort(Comparator.comparingInt(Range::lo));
        List<Range> merged = new ArrayList<>();
        for (Range r : sorted) {
            if (!merged.isEmpty() && r.lo() <= merged.get(merged.size() - 1).hi() + 1) {
                Range last = merged.remove(merged.size() - 1);
                merged.add(new Range(last.lo(), Math.max(last.hi(), r.hi())));
            } else {
                merged.add(r);
            }
        }
        ranges = List.copyOf(merged);
    }

    /** @return the empty set */
    public static CharSet empty() {
        return new CharSet(List.of());
    }

    /** @return a set containing the single code unit {@code c} */
    public static CharSet ofChar(int c) {
        return new CharSet(List.of(new Range(c, c)));
    }

    /** @return a set containing {@code lo..hi} inclusive */
    public static CharSet range(int lo, int hi) {
        return new CharSet(List.of(new Range(lo, hi)));
    }

    /** @return a set containing every character of {@code chars} */
    public static CharSet of(String chars) {
        List<Range> rs = new ArrayList<>();
        for (int i = 0; i < chars.length(); i++) {
            rs.add(new Range(chars.charAt(i), chars.charAt(i)));
        }
        return new CharSet(rs);
    }

    /** @return a set built from {@code lo, hi} pairs */
    public static CharSet ofRanges(int... pairs) {
        List<Range> rs = new ArrayList<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            rs.add(new Range(pairs[i], pairs[i + 1]));
        }
        return new CharSet(rs);
    }

    /**
     * Membership test (binary search).
     *
     * @param c a code unit
     * @return {@code true} if contained
     */
    public boolean contains(int c) {
        int lo = 0;
        int hi = ranges.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Range r = ranges.get(mid);
            if (c < r.lo()) {
                hi = mid - 1;
            } else if (c > r.hi()) {
                lo = mid + 1;
            } else {
                return true;
            }
        }
        return false;
    }

    /** @return {@code true} if no code unit is contained */
    public boolean isEmpty() {
        return ranges.isEmpty();
    }

    /** @return number of code units contained */
    public int size() {
        int n = 0;
        for (Range r : ranges) {
            n += r.hi() - r.lo() + 1;
        }
        return n;
    }

    /** @return this ∪ other */
    public CharSet union(CharSet other) {
        List<Range> all = new ArrayList<>(ranges);
        all.addAll(other.ranges);
        return new CharSet(all);
    }

    /** @return this ∖ other */
    public CharSet minus(CharSet other) {
        List<Range> out = new ArrayList<>();
        for (Range r : ranges) {
            int cur = r.lo();
            for (Range o : other.ranges) {
                if (o.hi() < cur) {
                    continue;
                }
                if (o.lo() > r.hi()) {
                    break;
                }
                if (o.lo() > cur) {
                    out.add(new Range(cur, o.lo() - 1));
                }
                cur = Math.max(cur, o.hi() + 1);
                if (cur > r.hi()) {
                    break;
                }
            }
            if (cur <= r.hi()) {
                out.add(new Range(cur, r.hi()));
            }
        }
        return new CharSet(out);
    }

    /**
     * Adds the opposite-case counterpart of every letter, for case-insensitive grammars.
     *
     * @return the case-folded set
     */
    public CharSet withCaseVariants() {
        List<Range> all = new ArrayList<>(ranges);
        for (Range r : ranges) {
            if (r.hi() - r.lo() > 0x3000) {
                continue; // huge sets (e.g. {All Letters}) are already case-complete
            }
            for (int c = r.lo(); c <= r.hi(); c++) {
                int lower = Character.toLowerCase(c);
                int upper = Character.toUpperCase(c);
                if (lower != c && lower <= MAX_CHAR) {
                    all.add(new Range(lower, lower));
                }
                if (upper != c && upper <= MAX_CHAR) {
                    all.add(new Range(upper, upper));
                }
            }
        }
        return new CharSet(all);
    }

    /** @return every contained character as a string (the CGT on-disk representation) */
    public String toRawChars() {
        StringBuilder sb = new StringBuilder(size());
        for (Range r : ranges) {
            for (int c = r.lo(); c <= r.hi(); c++) {
                sb.append((char) c);
            }
        }
        return sb.toString();
    }
}
