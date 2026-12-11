package com.semiheren.lorecaravan.wiki.internal.service;

import java.util.ArrayList;
import java.util.List;

import com.github.difflib.DiffUtils;
import com.github.difflib.algorithm.myers.MeyersDiffWithLinearSpace;
import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Patch;

import org.springframework.stereotype.Component;

import com.semiheren.lorecaravan.wiki.internal.dto.DiffResult;
import com.semiheren.lorecaravan.wiki.internal.dto.DiffRow;
import com.semiheren.lorecaravan.wiki.internal.dto.DiffRow.Type;

/**
 * Line based comparison of two texts for the diff table. Unchanged lines far from a change are folded into one GAP
 * row. The rows hold plain text only; templates must print it escaped.
 */
@Component
public class DiffService {

    /** Lines of both texts together (after the common start and end were cut off) that are still compared. */
    static final int MAX_LINES = 4_000;
    static final int CONTEXT = 3;

    public DiffResult diff(String before, String after) {
        List<String> left = lines(before);
        List<String> right = lines(after);
        int prefix = 0;
        int max = Math.min(left.size(), right.size());
        while (prefix < max && left.get(prefix).equals(right.get(prefix))) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < max - prefix
                && left.get(left.size() - 1 - suffix).equals(right.get(right.size() - 1 - suffix))) {
            suffix++;
        }
        List<String> leftMid = left.subList(prefix, left.size() - suffix);
        List<String> rightMid = right.subList(prefix, right.size() - suffix);
        if (leftMid.size() + rightMid.size() > MAX_LINES) {
            return new DiffResult(List.of(), true, false);
        }
        // the linear space variant needs memory in proportion to the lines, not to their square
        Patch<String> patch = DiffUtils.diff(leftMid, rightMid, new MeyersDiffWithLinearSpace<String>(), null);
        if (patch.getDeltas().isEmpty()) {
            return new DiffResult(List.of(), false, true);
        }
        List<DiffRow> rows = new ArrayList<>();
        int a = 0;
        int b = 0;
        for (int[] hunk : hunks(patch, prefix)) {
            int sourcePos = hunk[0];
            while (a < sourcePos) {
                rows.add(new DiffRow(Type.SAME, a + 1, left.get(a), b + 1, right.get(b), 0));
                a++;
                b++;
            }
            int removed = hunk[1];
            int added = hunk[2];
            for (int i = 0; i < Math.max(removed, added); i++) {
                boolean hasLeft = i < removed;
                boolean hasRight = i < added;
                Type type = hasLeft && hasRight ? Type.CHANGE : hasLeft ? Type.DEL : Type.ADD;
                rows.add(new DiffRow(type, hasLeft ? a + i + 1 : null, hasLeft ? left.get(a + i) : null,
                        hasRight ? b + i + 1 : null, hasRight ? right.get(b + i) : null, 0));
            }
            a += removed;
            b += added;
        }
        while (a < left.size()) {
            rows.add(new DiffRow(Type.SAME, a + 1, left.get(a), b + 1, right.get(b), 0));
            a++;
            b++;
        }
        return new DiffResult(fold(rows), false, false);
    }

    /**
     * The changed regions as {sourcePosition, removed, added}. The linear space algorithm reports an insertion and a
     * deletion at the same place as two deltas; they are joined so that a replaced line shows as one CHANGE row.
     */
    private static List<int[]> hunks(Patch<String> patch, int offset) {
        List<int[]> hunks = new ArrayList<>();
        int[] last = null;
        int lastTargetEnd = -1;
        for (AbstractDelta<String> delta : patch.getDeltas()) {
            int sourcePos = offset + delta.getSource().getPosition();
            int targetPos = offset + delta.getTarget().getPosition();
            if (last != null && last[0] + last[1] == sourcePos && lastTargetEnd == targetPos) {
                last[1] += delta.getSource().size();
                last[2] += delta.getTarget().size();
            } else {
                last = new int[] {sourcePos, delta.getSource().size(), delta.getTarget().size()};
                hunks.add(last);
            }
            lastTargetEnd = targetPos + delta.getTarget().size();
        }
        return hunks;
    }

    private static List<String> lines(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        return List.of(text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1));
    }

    /** Keeps {@link #CONTEXT} unchanged rows around each change and replaces longer unchanged runs by a GAP row. */
    private static List<DiffRow> fold(List<DiffRow> rows) {
        boolean[] keep = new boolean[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).type() != Type.SAME) {
                for (int j = Math.max(0, i - CONTEXT); j <= Math.min(rows.size() - 1, i + CONTEXT); j++) {
                    keep[j] = true;
                }
            }
        }
        List<DiffRow> folded = new ArrayList<>();
        int skipped = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (keep[i]) {
                if (skipped > 0) {
                    folded.add(new DiffRow(Type.GAP, null, null, null, null, skipped));
                    skipped = 0;
                }
                folded.add(rows.get(i));
            } else {
                skipped++;
            }
        }
        if (skipped > 0) {
            folded.add(new DiffRow(Type.GAP, null, null, null, null, skipped));
        }
        return folded;
    }
}
