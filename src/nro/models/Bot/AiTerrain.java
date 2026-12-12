package nro.models.Bot;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import nro.models.data.DataGame;
import nro.models.map.Map;

/** Collision flags shared with the client, for AI movement only. */
final class AiTerrain {

    private static final int TILE_SIZE = 24;
    private static final int TILE_IDS = 256;
    private static final int RIGHTWARD_BLOCK = 4;
    private static final int LEFTWARD_BLOCK = 8;
    private static final int CEILING_BLOCK = 8192;
    private static final int SIDE_CLEARANCE = 11;
    private static final int WALK_PROBE_HEIGHT = 16;
    private static final int AIR_PROBE_HEIGHT = 1;
    private static final int CEILING_PROBE_HEIGHT = 8;
    private static final int PROBE_SPACING = 6;

    private AiTerrain() {}

    private static final class TileSets {
        private static final int[][] FLAGS = loadFlags();
    }

    private static int[][] loadFlags() {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(DataGame.readTileSetInfo()))) {
            int[][] sets = new int[input.readUnsignedByte()][TILE_IDS];
            for (int[] flags : sets) {
                int ruleCount = input.readUnsignedByte();
                for (int rule = 0; rule < ruleCount; rule++) {
                    int mask = input.readInt();
                    int sprites = input.readUnsignedByte();
                    for (int sprite = 0; sprite < sprites; sprite++) {
                        flags[input.readUnsignedByte()] |= mask;
                    }
                }
            }
            return sets;
        } catch (IOException error) {
            // A map fixture can supply its own floors without supplying a tileset.
            return new int[0][];
        }
    }

    static int flagsAt(Map map, int x, int y) {
        if (map == null || !map.isInside(x, y)) {
            return 0;
        }
        int set = Byte.toUnsignedInt(map.tileId) - 1;
        int column = x / TILE_SIZE;
        int row = y / TILE_SIZE;
        int[][] flags = TileSets.FLAGS;
        if (set < 0 || set >= flags.length || row >= map.tileMap.length) {
            return 0;
        }
        int[] tiles = map.tileMap[row];
        return tiles == null || column >= tiles.length ? 0 : flags[set][tiles[column] & 0xff];
    }

    static boolean canTraverse(Map map, int fromX, int fromY, int toX, int toY, boolean grounded) {
        if (map == null || !map.isInside(fromX, fromY) || !map.isInside(toX, toY)) {
            return false;
        }
        int dx = toX - fromX;
        int dy = toY - fromY;
        int span = Math.max(Math.abs(dx), Math.abs(dy));
        int samples = (span + PROBE_SPACING - 1) / PROBE_SPACING;
        int sideHeight = grounded ? WALK_PROBE_HEIGHT : AIR_PROBE_HEIGHT;
        int side = dx > 0 ? SIDE_CLEARANCE : -SIDE_CLEARANCE - 1;
        int sideMask = dx > 0 ? RIGHTWARD_BLOCK : LEFTWARD_BLOCK;
        for (int sample = 1; sample <= samples; sample++) {
            int x = fromX + (int) ((long) dx * sample / samples);
            int y = fromY + (int) ((long) dy * sample / samples);
            if (dx != 0 && (flagsAt(map, x + side, y - sideHeight) & sideMask) != 0
                    || dy < 0 && (flagsAt(map, x, y - CEILING_PROBE_HEIGHT) & CEILING_BLOCK) != 0) {
                return false;
            }
        }
        return true;
    }
}
