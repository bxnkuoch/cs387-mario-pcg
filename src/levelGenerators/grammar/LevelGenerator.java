package levelGenerators.grammar;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import engine.core.MarioGame;
import engine.core.MarioLevelGenerator;
import engine.core.MarioLevelModel;
import engine.core.MarioResult;
import engine.core.MarioTimer;
import engine.helper.GameStatus;

/**
 * Grammar-based constructive level generator with agent-based validation
 * generation + testing the level
 *
 * Grammar (pacing):
 *   Level   -> Intro Body Outro
 *   Body    -> Phase(1) Phase(2) ... Phase(k)        difficulty ramps 0 -> 1
 *   Phase   -> Challenge Challenge [Challenge] Rest  (tension / release)
 *   Challenge -> Gap | Pipes | Stairs | EnemyGroup | Platforms | Cannon | Hill
 *   Rest    -> Flat ground with coins / bonus blocks, no enemies
 *
 * Each chunk is built from parameterised rules whose parameters are clamped
 * by the current difficulty and by hard fairness constraints (e.g. max gap width,
 * max step height), so every chunk is jumpable by design. The finished level
 * is then played by the Robin Baumgarten A* agent; if it does not win, the
 * level is regenerated from a derived seed (up to MAX_ATTEMPTS).
 * Same seed -> same level (all "randomness" comes from one java.util.Random).
 */
public class LevelGenerator implements MarioLevelGenerator {
    // fairness constraints (such that small Mario can clear these comfortably)
    private static final int MAX_GAP = 4;
    private static final int MAX_STEP = 3; // max ground height change between chunks
    private static final int MIN_GROUND = 2; // ground thickness (rows) at base level
    private static final int MAX_GROUND = 6;
    public static final int MAX_ATTEMPTS = 20;

    private final long baseSeed;
    private final boolean validate;
    private Random rnd;
    private MarioLevelModel model;
    private int H, W;

    // level is a grid of characters200 columns wide and 16 rows tall. Row 0 is the top and row 15 is the bottom
    // Generator builds left to right and tracks these two vars as it goes along
    private int ground; // tracking current ground height in rows
    private int x; // tracking current write column

    private double diff; // tacking current difficulty 0..1

    public int lastAttempts = 0;
    public long lastSeedUsed = 0;
    public MarioResult lastResult = null;

    public LevelGenerator() { this(System.currentTimeMillis(), true); }

    public LevelGenerator(long seed, boolean validate) {
        this.baseSeed = seed;
        this.validate = validate;
    }

    @Override
    public String getGeneratorName() { return "GrammarPacingGenerator"; }

    @Override
    public String getGeneratedLevel(MarioLevelModel model, MarioTimer timer) {
        String level = null;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            long seed = baseSeed * 1000003L + attempt;
            level = build(model, seed);
            lastAttempts = attempt + 1;
            lastSeedUsed = seed;
            if (!validate) return level;
            lastResult = new MarioGame().runGame(new agents.robinBaumgarten.Agent(), level, 60, 0);
            if (lastResult.getGameStatus() == GameStatus.WIN) return level;
        }
        return level; // best effort (should not happen in practice)
    }

    // build ---------------
    private String build(MarioLevelModel m, long seed) {
        this.rnd = new Random(seed); // all randomnes comes from this object
        this.model = m;
        this.W = m.getWidth();
        this.H = m.getHeight();
        m.clearMap();
        ground = MIN_GROUND;
        x = 0;

        // intro : safe flat start
        diff = 0;
        flat(8);
        model.setBlock(2, H - ground - 1, MarioLevelModel.MARIO_START);

        // body: phases until we approach the end
        int outro = 14;
        while (x < W - outro - 12) {
            // two or three challenges
            int challenges = 2 + rnd.nextInt(2);
            for (int c = 0; c < challenges && x < W - outro - 12; c++) {
                diff = Math.min(1.0, (double) x / (W - outro));
                // difficulty = how far along we are
                challenge();
            }
            if (x < W - outro - 12) rest();
        }
        // fills remaining body with flat ground
        diff = 0;
        changeGround(MIN_GROUND - ground);
        flat(W - x);

        // outro: staircase + flag
        int sx = W - outro + 1;
        for (int i = 0; i < 4; i++)
            for (int j = 0; j <= i; j++)
                model.setBlock(sx + i, H - ground - 1 - j, MarioLevelModel.PYRAMID_BLOCK);
        model.setBlock(W - 4, H - ground - 1, MarioLevelModel.MARIO_EXIT);
        return model.getMap();
    }

    // grammar --------------------------
    private void challenge() {
        // weights shift with difficulty: hazards become more common later
        // so pick is weighted random choice i.e. a rule with weight = 3 is 3x more likely as one with weight = 1
        double[] w = {
                1.0 + 2 * diff,  // gap
                1.5,             // pipes
                1.0,             // stairs
                1.0 + diff,      // enemy group
                1.0,             // platforms
                0.3 + diff,      // cannon
                1.0              // hill (ground height change)
        };
        switch (pick(w)) {
            case 0: gap(); break;
            case 1: pipes(); break;
            case 2: stairs(); break;
            case 3: enemyGroup(); break;
            case 4: platforms(); break;
            case 5: cannon(); break;
            default: hill(); break;
        }
    }

    private void rest() {
        int len = 5 + rnd.nextInt(4);
        int start = x;
        flat(len);
        int y = top() - 4;
        if (rnd.nextDouble() < 0.6) {
            for (int i = 1; i < len - 1; i++) model.setBlock(start + i, y + 1, MarioLevelModel.COIN);
        } else {
            for (int i = 1; i < len - 1; i++)
                model.setBlock(start + i, y, rnd.nextDouble() < 0.3 ? MarioLevelModel.COIN_QUESTION_BLOCK : MarioLevelModel.NORMAL_BRICK);
            if (rnd.nextDouble() < 0.3) model.setBlock(start + len / 2, y, MarioLevelModel.SPECIAL_QUESTION_BLOCK);
        }
    }

    // rules ---------------------------------
    private void gap() {
        flat(2 + rnd.nextInt(2));
        int width = 2 + (int) Math.round(diff * (MAX_GAP - 2)) - rnd.nextInt(2);
        width = clamp(width, 2, MAX_GAP);
        x += width; // leaves columns empty
        if (rnd.nextDouble() < 0.4) changeGround(rnd.nextInt(3) - 1);
        flat(3 + rnd.nextInt(2));
    }

    private void pipes() {
        int n = 1 + rnd.nextInt(2 + (int) (diff * 2));
        flat(2);
        for (int i = 0; i < n; i++) {
            int h = 2 + rnd.nextInt(2 + (int) Math.round(diff));  // 2..4 tall
            h = Math.min(h, 4);
            char type = rnd.nextDouble() < 0.4 * diff ? MarioLevelModel.PIPE_FLOWER : MarioLevelModel.PIPE;
            flat(2);
            int y0 = top();
            for (int j = 1; j <= h; j++) {
                model.setBlock(x - 2, y0 - j + 1, type);
                model.setBlock(x - 1, y0 - j + 1, type);
            }
            // between pipes: room to land, maybe an enemy
            int space = 3 + rnd.nextInt(3);
            int s = x;
            flat(space);
            if (rnd.nextDouble() < diff) model.setBlock(s + space / 2, top(), MarioLevelModel.GOOMBA);
        }
    }

    private void stairs() {
        int h = 2 + rnd.nextInt(3); // 2..4
        boolean down = rnd.nextBoolean();
        boolean gapBetween = down && diff > 0.4 && rnd.nextDouble() < 0.5;
        flat(2);
        int base = top();
        for (int i = 0; i < h; i++) {
            flat(1);
            for (int j = 0; j <= i; j++) model.setBlock(x - 1, base - j, MarioLevelModel.PYRAMID_BLOCK);
        }
        if (down) {
            if (gapBetween) x += 2; else flat(1);
            for (int i = h - 1; i >= 0; i--) {
                flat(1);
                for (int j = 0; j <= i; j++) model.setBlock(x - 1, base - j, MarioLevelModel.PYRAMID_BLOCK);
            }
        } else {
            // top platform then drop
            for (int k = 0; k < 2; k++) {
                flat(1);
                for (int j = 0; j < h; j++) model.setBlock(x - 1, base - j, MarioLevelModel.PYRAMID_BLOCK);
            }
        }
        flat(3);
    }

    private void enemyGroup() {
        int len = 8 + rnd.nextInt(5);
        int start = x;
        flat(len);
        int count = 1 + (int) Math.round(diff * 3) + rnd.nextInt(2);
        char[] pool = diff < 0.3 ? new char[]{MarioLevelModel.GOOMBA}
                : diff < 0.6 ? new char[]{MarioLevelModel.GOOMBA, MarioLevelModel.GREEN_KOOPA, MarioLevelModel.RED_KOOPA}
                : new char[]{MarioLevelModel.GOOMBA, MarioLevelModel.GREEN_KOOPA, MarioLevelModel.RED_KOOPA,
                MarioLevelModel.SPIKY, MarioLevelModel.GOOMBA_WINGED, MarioLevelModel.GREEN_KOOPA_WINGED};
        for (int i = 0; i < count; i++) {
            int ex = start + 2 + rnd.nextInt(len - 3);
            if (model.getBlock(ex, top()) == MarioLevelModel.EMPTY)
                model.setBlock(ex, top(), pool[rnd.nextInt(pool.length)]);
        }
        // optional block row above the enemies (cover / power-up)
        if (rnd.nextDouble() < 0.5) {
            int bx = start + 2 + rnd.nextInt(Math.max(1, len - 6));
            for (int i = 0; i < 4; i++)
                model.setBlock(bx + i, top() - 4, i == 1 ? MarioLevelModel.SPECIAL_QUESTION_BLOCK : MarioLevelModel.NORMAL_BRICK);
        }
    }

    private void platforms() {
        // floating brick platforms over a gap, reachable with a normal jump
        flat(3);
        int y = top() - 3;
        int segs = 2 + rnd.nextInt(2);
        for (int s = 0; s < segs; s++) {
            int len = 3 + rnd.nextInt(2);
            int gapW = 2 + rnd.nextInt(2);
            // ground under the platform area only if easy
            boolean hole = diff > 0.3 && rnd.nextDouble() < 0.6;
            for (int i = 0; i < len; i++) model.setBlock(x + i, y, rnd.nextDouble() < 0.2 ? MarioLevelModel.COIN_QUESTION_BLOCK : MarioLevelModel.NORMAL_BRICK);
            if (hole) {
                x += len; // gap under the bricks (bricks are the path; width <= 4)
                flat(gapW); // ground segment between
            } else {
                flat(len + gapW);
            }
        }
        flat(3);
    }

    private void cannon() {
        flat(3);
        int h = 1 + rnd.nextInt(2);
        for (int j = 0; j < h; j++) model.setBlock(x - 1, top() - j, MarioLevelModel.BULLET_BILL);
        flat(5 + rnd.nextInt(3));
    }

    private void hill() {
        int d = rnd.nextBoolean() ? 1 + rnd.nextInt(MAX_STEP) : -(1 + rnd.nextInt(MAX_STEP));
        flat(2);
        changeGround(d);
        int start = x;
        int len = 5 + rnd.nextInt(5);
        flat(len);
        if (rnd.nextDouble() < diff) model.setBlock(start + len / 2, top(), MarioLevelModel.GOOMBA);
        if (rnd.nextDouble() < 0.4) model.setBlock(start + 1, top() - 1, MarioLevelModel.COIN);
    }


    // helpers below here: ------------------------------------------------
    // row index of the first empty tile above the ground at the current height
    private int top() { return H - ground - 1; }

    // raise or lower ground for the columns that follow
    private void changeGround(int delta) {
        ground = clamp(ground + clamp(delta, -MAX_STEP, MAX_STEP), MIN_GROUND, MAX_GROUND);
    }

    private void flat(int len) {
        for (int i = 0; i < len && x < W; i++, x++)
            for (int y = H - ground; y < H; y++) model.setBlock(x, y, MarioLevelModel.GROUND);
    }

    private int pick(double[] w) {
        double sum = 0;
        for (double v : w) sum += v;
        double r = rnd.nextDouble() * sum;
        for (int i = 0; i < w.length; i++) { r -= w[i]; if (r <= 0) return i; }
        return w.length - 1;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}