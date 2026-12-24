package com.cirserver.createciraddition.client;

/** One client tick of short, positional machine sounds. Reuse storage on dense rigs. */
final class MachineSoundBatch {
    enum Layer { HISS, STEAM, FIXED_HIT, ROTOR_HIT, BREAK }

    private static final int RADIUS = 6;
    private static final int MAX_GROUPS = 64;
    private static final float MAX_GAIN = 3;
    private final Group[] groups = new Group[MAX_GROUPS];
    private int size;

    static final class Group {
        Layer layer;
        double x, y, z;
        float volume, pitch;
        long seed;
        private double anchorX, anchorY, anchorZ, nearest;
        private int count;

        float gainAdjustedVolume() {
            // Above 1 Minecraft also increases the attenuation radius. Keep the original reach.
            // The 0.25 hit and 1.0 break of one drill are a single acoustic event.
            // Boosting only the hit makes a second impact stand out behind a casing.
            if (layer == Layer.ROTOR_HIT || layer == Layer.FIXED_HIT || layer == Layer.BREAK
                    || count == 1 || volume >= 1) return volume;
            return Math.min(1f, volume * Math.min(MAX_GAIN, (float)Math.sqrt(count)));
        }

        private boolean matches(Layer layer, double x, double y, double z, float volume, float pitch) {
            // Boiler hiss deliberately randomizes its pitch on each puff. Keep the nearest puff's pitch.
            if (this.layer != layer || this.volume != volume || (layer != Layer.HISS && this.pitch != pitch))
                return false;
            double dx = x - anchorX, dy = y - anchorY, dz = z - anchorZ;
            return dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS;
        }
    }

    boolean add(Layer layer, double x, double y, double z, float volume, float pitch, long seed, double distanceSq) {
        int i = 0;
        while (i < size && !groups[i].matches(layer, x, y, z, volume, pitch)) i++;
        if (i == groups.length) return false; // Leave overflow to the original caller.
        Group group = groups[i];
        if (i == size) {
            if (group == null) groups[i] = group = new Group();
            size++;
            group.layer = layer;
            group.volume = volume;
            group.anchorX = x;
            group.anchorY = y;
            group.anchorZ = z;
            group.count = 0;
        }
        if (group.count++ == 0 || distanceSq < group.nearest) {
            group.nearest = distanceSq;
            group.x = x;
            group.y = y;
            group.z = z;
            group.pitch = pitch;
            group.seed = seed;
        }
        return true;
    }

    int size() { return size; }
    Group get(int index) { return groups[index]; }
    void clear() { size = 0; }
}
