package org.arena.capture;

/**
 * A second, independent witness for the Starter card-placement preview.
 * A warm cast in just one corner can be a troop, a spell, or video color.
 * Only an asymmetric, field-wide restriction across both upper lanes counts.
 */
final class StarterSelection {
    private static final int W = 384, H = 806;
    private static final int[] UPPER = {86,265, 142,281, 167,309, 235,283, 258,310, 309,267};
    private static final int[] LOWER = {100,425, 126,407, 182,421, 230,430, 250,407, 281,432};
    private static final int INVALID = 0, STILL = 1, RESTRICTED = 2, OTHER = 3;

    static boolean tinted(int[] clear, int clearTop, int[] pitch, int dx, int dy) {
        if (pitch == null || pitch.length != W * H || clear == null || clear.length % W != 0
                || clearTop < 0 || clearTop > 260 || clear.length / W + clearTop < 437
                || Math.abs((long) dx) > 6 || Math.abs((long) dy) > 6) return false;
        int left = 0, right = 0, lowerStill = 0, lowerWarm = 0;
        for (int i = 0; i < UPPER.length; i += 2) {
            if (patch(clear, clearTop, pitch, dx, dy, UPPER[i], UPPER[i+1]) == RESTRICTED) {
                if (i < UPPER.length / 2) left++;
                else right++;
            }
            int lower = patch(clear, clearTop, pitch, dx, dy, LOWER[i], LOWER[i+1]);
            if (lower == STILL) lowerStill++;
            if (lower == RESTRICTED) lowerWarm++;
        }
        return left >= 2 && right >= 2 && lowerStill >= 4 && lowerWarm == 0;
    }

    private static int patch(int[] clear, int top, int[] pitch, int dx, int dy, int cx, int cy) {
        int lawn = 0, warm = 0, neutral = 0;
        for (int y=cy-4; y<=cy+4; y++) {
            for (int x=cx-4; x<=cx+4; x++) {
                int a=clear[(y-top)*W+x], ar=a>>>16&255, ag=a>>>8&255, ab=a&255;
                if (ag < 88 || ag >= 232 || ag <= ar+4 || ag <= ab+55) continue;
                lawn++;
                int b=pitch[(y+dy)*W+x+dx], dr=(b>>>16&255)-ar, dg=(b>>>8&255)-ag, db=(b&255)-ab;
                if (dr >= 14 && dr-dg > 32) warm++;
                if (Math.abs(dr)<=19 && Math.abs(dg)<=19 && Math.abs(db)<=19) neutral++;
            }
        }
        if(lawn < 32) return INVALID;
        if(warm*4 >= lawn*3) return RESTRICTED;
        if(neutral*4 >= lawn*3) return STILL;
        return OTHER;
    }
}
