package com.github.NGoedix.videoplayer.media;

/**
 * A decoded picture, ready to upload.
 *
 * @param srcW   size of the original
 * @param frames pixels of each frame in the texture's byte order (ABGR ints), {@code px * py} each
 * @param ends   when each frame ends, in milliseconds from the start of the loop
 */
record Picture(int srcW, int srcH, int px, int py, boolean smooth, int[][] frames, int[] ends) {

    int frameAt(long ms) {
        if (frames.length == 1) return 0;
        int t = (int) (Math.max(0, ms) % ends[ends.length - 1]);
        int low = 0, high = ends.length - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (t < ends[mid]) high = mid;
            else low = mid + 1;
        }
        return low;
    }
}
