package dev.effortlessbridge.shape;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ShapesTest {
    /**
     * Each line of the file is a random request with the number of blocks that Effortless Building 4.4.1
     * itself makes of it, and a hash of their positions in order.
     */
    @Test
    void matchesTheMod() throws IOException {
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(
                getClass().getResourceAsStream("/shapes-4.4.1.txt"), StandardCharsets.UTF_8))) {
            int count = 0;
            for (String line; (line = lines.readLine()) != null; count++) {
                String[] f = line.split(" ");
                ShapeOptions options = new ShapeOptions(ActionOption.valueOf(f[8]), ActionOption.valueOf(f[9]),
                        ActionOption.valueOf(f[10]), ActionOption.valueOf(f[11]), ActionOption.valueOf(f[12]));
                AtomicInteger blocks = new AtomicInteger();
                AtomicInteger hash = new AtomicInteger(1);
                Shapes.generate(BuildMode.valueOf(f[0]), pos(f[1], f[2], f[3]), pos(f[4], f[5], f[6]),
                        f[7].equals("-") ? null : pos(f[7].split(":")), options, Integer.parseInt(f[13]), (x, y, z) -> {
                            blocks.incrementAndGet();
                            hash.set(31 * (31 * (31 * hash.get() + x) + y) + z);
                        });
                assertEquals(f[14] + " " + f[15], blocks + " " + hash, line);
            }
            assertEquals(312, count);
        }
    }

    private static Pos pos(String... parts) {
        return new Pos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }
}
