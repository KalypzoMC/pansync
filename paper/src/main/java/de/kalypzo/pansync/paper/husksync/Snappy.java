package de.kalypzo.pansync.paper.husksync;

/** Snappy's block format, without another library. */
final class Snappy {

    private Snappy() {}

    /** Damaged data ends in an exception. */
    static byte[] decompress(byte[] data) {
        int at = 0;
        int length = 0;
        for (int shift = 0; ; shift += 7) {
            byte b = data[at++];
            length |= (b & 0x7F) << shift;
            if (b >= 0) break;
        }
        // Nothing gets smaller than 1/64 (a copy of 64 bytes takes 3), so a damaged length cannot eat the memory
        if (length < 0 || length > 64L * data.length) throw new IllegalArgumentException("Snappy: unmögliche Länge " + length);
        byte[] out = new byte[length];
        int to = 0;
        while (at < data.length) {
            int tag = data[at++] & 0xFF;
            int kind = tag & 3;
            int size = (tag >> 2) + 1;
            if (kind == 0) {
                if (size > 60) {
                    int extra = size - 60;
                    size = number(data, at, extra) + 1;
                    at += extra;
                }
                System.arraycopy(data, at, out, to, size);
                at += size;
                to += size;
                continue;
            }
            int offset;
            if (kind == 1) {
                size = (tag >> 2 & 7) + 4;
                offset = (tag >> 5) << 8 | data[at++] & 0xFF;
            } else {
                int extra = kind == 2 ? 2 : 4;
                offset = number(data, at, extra);
                at += extra;
            }
            if (offset <= 0) throw new IllegalArgumentException("Snappy: Verweis auf sich selbst");
            for (int end = to + size; to < end; to++) out[to] = out[to - offset]; // may overlap itself
        }
        if (to != length) throw new IllegalArgumentException("Snappy: " + to + " statt " + length + " Bytes");
        return out;
    }

    private static int number(byte[] data, int at, int bytes) {
        int value = 0;
        for (int i = 0; i < bytes; i++) value |= (data[at + i] & 0xFF) << 8 * i;
        return value;
    }
}
