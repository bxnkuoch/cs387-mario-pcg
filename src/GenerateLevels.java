import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import engine.core.MarioGame;
import engine.core.MarioLevelModel;
import engine.core.MarioResult;
import engine.core.MarioTimer;

/**
 * Acts as driver for levelGenerators.grammar.LevelGenerator. generates batch of level
 * Writes outDir/lvl-<i>.txt plus outDir/metrics.csv. Level i uses seed baseSeed+i,
 * So same arguments should yield the same levels
 */
public class GenerateLevels {
    public static void main(String[] args) throws IOException {
        int count = args.length > 0 ? Integer.parseInt(args[0]) : 20;
        long baseSeed = args.length > 1 ? Long.parseLong(args[1]) : 387;
        String outDir = args.length > 2 ? args[2] : "levels/DBGP";
        int width = args.length > 3 ? Integer.parseInt(args[3]) : 200;
        System.out.println("Writing levels to: " + new File(outDir).getAbsolutePath());
        new File(outDir).mkdirs();

        List<String> levels = new ArrayList<>();
        // main loop will give us 1 level per seed
        try (PrintWriter csv = new PrintWriter(outDir + "/metrics.csv")) {
            csv.println("level,seed,attempts,astar_status,astar_completion,astar_jumps,enemies,gaps,pipes,blocks,coins,rerun_status");
            for (int i = 1; i <= count; i++) {
                long seed = baseSeed + i;
                // instantiate generator with seed, (true turns on A* validation so we only return level agent finishes)
                levelGenerators.grammar.LevelGenerator gen = new levelGenerators.grammar.LevelGenerator(seed, true);
                // Framework's standard generator interface. the mariotimer is ultimately ignored
                String level = gen.getGeneratedLevel(new MarioLevelModel(width, 16), new MarioTimer(5 * 60 * 1000));
                Files.write(Paths.get(outDir, "lvl-" + i + ".txt"), level.getBytes());
                levels.add(level);

                MarioResult r = gen.lastResult;
                // second, independent run to check the result is stable
                MarioResult r2 = new MarioGame().runGame(new agents.robinBaumgarten.Agent(), level, 60, 0);
                int[] m = metrics(level);
                csv.printf("lvl-%d.txt,%d,%d,%s,%.2f,%d,%d,%d,%d,%d,%d,%s%n", i, seed, gen.lastAttempts,
                        r.getGameStatus(), r.getCompletionPercentage(), r.getNumJumps(),
                        m[0], m[1], m[2], m[3], m[4], r2.getGameStatus());
                System.out.printf("lvl-%d seed=%d attempts=%d A*=%s (rerun %s) enemies=%d gaps=%d%n",
                        i, seed, gen.lastAttempts, r.getGameStatus(), r2.getGameStatus(), m[0], m[1]);
            }
        }
        System.out.printf("Mean pairwise tile difference (variety): %.1f%%%n", 100 * variety(levels));
    }

    // counts / aggregates number of enemies, gaps (columns with no floor), pipe tiles, bumpable blocks, coins
    static int[] metrics(String level) {
        String[] rows = level.split("\n");
        int[] m = new int[5];
        // g: goomba, k/r: koopa, y: spiky, uppercase denote winged variants
        String enemies = "gGkKrRyY", blocks = "S!@CUL?Q";
        for (String row : rows)
            for (char c : row.toCharArray()) {
                if (enemies.indexOf(c) >= 0) m[0]++;
                if (c == 't' || c == 'T') m[2]++;
                if (blocks.indexOf(c) >= 0) m[3]++;
                if (c == 'o') m[4]++;
            }
        String bottom = rows[rows.length - 1];
        boolean inGap = false;
        for (char c : bottom.toCharArray()) {
            if (c == '-' && !inGap) m[1]++;
            inGap = c == '-';
        }
        return m;
    }

    /** average fraction of differing tiles over all level pairs */
    static double variety(List<String> levels) {
        double sum = 0; int n = 0;
        // calculated by taking each pair of levels, counting where the characters differ, and dividing by level size.
        // then we average over all pairs
        for (int a = 0; a < levels.size(); a++)
            for (int b = a + 1; b < levels.size(); b++) {
                String s = levels.get(a), t = levels.get(b);
                int diff = 0, len = Math.min(s.length(), t.length());
                for (int k = 0; k < len; k++) if (s.charAt(k) != t.charAt(k)) diff++;
                sum += (double) diff / len; n++;
            }
        return n == 0 ? 0 : sum / n;
    }
}
