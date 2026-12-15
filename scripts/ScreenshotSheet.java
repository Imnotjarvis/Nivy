// Puts the pictures of screenshot tests side by side, for scripts/previewScreenshots.sh:
//
//   java scripts/ScreenshotSheet.java OUT LABEL BASE MODULE...
//
// Reads the pictures the tests just drew in each MODULE's Paparazzi report
// (build/reports/paparazzi/debug) and keeps them in OUT/LABEL, named as their reference images are.
// Takes each one's reference image at the git revision BASE into OUT/Before. Then writes a sheet a
// test method to OUT: a row a variant (light, dark, minimal), a column a version (Before, each label
// in the order of its first run, After last), cropped to what the test drew, and prints each sheet
// with what changed in it. Only the JDK: it runs wherever the build does.

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

public class ScreenshotSheet {
    static final String BEFORE = "Before";
    static final String AFTER = "After";
    static final Path REPORT = Path.of("build/reports/paparazzi/debug");
    static final Path REFERENCES = Path.of("src/test/snapshots/images");

    static final int GAP = 16;
    static final int MARGIN = 24;
    static final Color PAGE = Color.WHITE;
    static final Color TEXT = new Color(0x1C1B1F);
    static final Color GREY = new Color(0x6B6B70);
    static final Color EDGE = new Color(0xD0D0D4);

    /** Paparazzi's navigation bar: 48 dp, 54 px in a Pixel 6 Pro's picture 1000 px tall. */
    static final int NAV_BAR_MIN = 40;
    static final int NAV_BAR_MAX = 64;

    /** One picture: its test's class and method, its variant ("Light,Minimal") and file name. */
    record Shot(String module, String className, String method, String variant, String file, Path drawn) {
        String test() {
            return className + "#" + method;
        }

        String simpleClass() {
            return className.substring(className.lastIndexOf('.') + 1);
        }
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        if (args.length < 4) {
            System.err.println("Usage: java scripts/ScreenshotSheet.java OUT LABEL BASE MODULE...");
            System.exit(2);
        }
        Path out = Path.of(args[0]);
        String label = args[1];
        String base = args[2];
        List<Shot> shots = new ArrayList<>();
        for (int i = 3; i < args.length; i++) {
            shots.addAll(readReport(args[i]));
        }
        if (shots.isEmpty()) {
            System.err.println("The tests drew no pictures.");
            System.exit(1);
        }

        // A run without a label is After, which the next one replaces. A labelled run's pictures
        // stay until --clean, and it drops an earlier After, which it supersedes.
        Files.createDirectories(out.resolve(BEFORE));
        if (!label.equals(AFTER)) {
            deleteTree(out.resolve(AFTER));
        }
        List<String> labels = remember(out.resolve("labels.txt"), label);
        Path into = Files.createDirectories(out.resolve(label));
        for (Shot shot : shots) {
            Files.copy(shot.drawn(), into.resolve(shot.file()), StandardCopyOption.REPLACE_EXISTING);
            Path before = out.resolve(BEFORE).resolve(shot.file());
            if (!gitShow(base, shot.module() + "/" + REFERENCES + "/" + shot.file(), before)) {
                Files.deleteIfExists(before);
            }
        }

        List<String> columns = new ArrayList<>();
        columns.add(BEFORE);
        labels.stream().filter(it -> !it.equals(AFTER)).forEach(columns::add);
        if (labels.contains(AFTER)) {
            columns.add(AFTER);
        }

        Map<String, List<Shot>> byTest = new LinkedHashMap<>();
        shots.stream()
            .sorted(Comparator.comparing(Shot::test).thenComparing(it -> variantOrder(it.variant())))
            .forEach(it -> byTest.computeIfAbsent(it.test(), key -> new ArrayList<>()).add(it));

        Fonts fonts = Fonts.load();
        Set<String> names = new HashSet<>();
        for (List<Shot> test : byTest.values()) {
            Shot first = test.get(0);
            String name = sheetName(first.simpleClass() + "_" + first.method());
            if (!names.add(name)) {
                // The same class and method in another module.
                name = sheetName(Path.of(first.module()).getFileName() + "_" + name);
                names.add(name);
            }
            Path sheet = out.resolve(name);
            System.out.println(sheet + "  " + writeSheet(sheet, test, columns, out, base, fonts));
        }
    }

    /** The pictures in a module's Paparazzi report, which the script empties before the tests. */
    static List<Shot> readReport(String module) throws IOException {
        Path report = Path.of(module).resolve(REPORT);
        Path runs = report.resolve("runs");
        List<Shot> shots = new ArrayList<>();
        if (!Files.isDirectory(runs)) {
            return shots;
        }
        Pattern entry = Pattern.compile("\\{[^{}]*}");
        try (Stream<Path> files = Files.list(runs)) {
            for (Path run : files.sorted().toList()) {
                Matcher matcher = entry.matcher(Files.readString(run, StandardCharsets.UTF_8));
                while (matcher.find()) {
                    String json = matcher.group();
                    String testName = field(json, "testName");
                    String file = field(json, "file");
                    if (testName == null || file == null || !file.endsWith(".png")) {
                        continue; // a GIF's frames, or something this doesn't know
                    }
                    shots.add(shot(module, testName, field(json, "name"), report.resolve(file)));
                }
            }
        }
        return shots;
    }

    /**
     * Names a picture as Paparazzi names its reference image: the package, the class and the
     * method, joined by "_", with the snapshot's own name, if it has one, after.
     */
    static Shot shot(String module, String testName, String name, Path drawn) {
        int hash = testName.indexOf('#');
        String className = testName.substring(0, hash);
        String method = testName.substring(hash + 1);
        int dot = className.lastIndexOf('.');
        String file = className.substring(0, dot) + "_" + className.substring(dot + 1) + "_"
            + method.replaceAll("\\s", "_")
            + (name == null ? "" : "_" + name.toLowerCase(Locale.US).replaceAll("\\s", "_"))
            + ".png";
        String variant = "";
        int bracket = method.lastIndexOf('[');
        if (bracket >= 0 && method.endsWith("]")) {
            variant = method.substring(bracket + 1, method.length() - 1);
            method = method.substring(0, bracket);
        }
        if (name != null) {
            variant = variant.isEmpty() ? name : variant + "," + name;
        }
        return new Shot(module, className, method, variant, file, drawn);
    }

    /** A JSON string field of a flat object, unescaped; null when it's missing or not a string. */
    static String field(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        if (!m.find()) {
            return null;
        }
        String raw = m.group(1);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c != '\\') {
                text.append(c);
                continue;
            }
            char next = raw.charAt(++i);
            switch (next) {
                case 'u' -> {
                    text.append((char) Integer.parseInt(raw.substring(i + 1, i + 5), 16));
                    i += 4;
                }
                case 'n' -> text.append('\n');
                case 't' -> text.append('\t');
                case 'r' -> text.append('\r');
                case 'b' -> text.append('\b');
                case 'f' -> text.append('\f');
                default -> text.append(next);
            }
        }
        return text.toString();
    }

    /** Light before dark, then default colors before minimal ones; other variants by name. */
    static String variantOrder(String variant) {
        int theme = variant.contains("Dark") ? 1 : 0;
        int colors = variant.contains("Minimal") ? 1 : 0;
        return theme + "" + colors + variant;
    }

    /** The labels in the order of their first run, this run's added. */
    static List<String> remember(Path file, String label) throws IOException {
        List<String> labels = new ArrayList<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file)) {
                if (!line.isBlank() && Files.isDirectory(file.resolveSibling(line))) {
                    labels.add(line);
                }
            }
        }
        if (!label.equals(AFTER)) {
            labels.remove(AFTER);
        }
        if (!labels.contains(label)) {
            labels.add(label);
        }
        Files.write(file, labels);
        return labels;
    }

    static boolean gitShow(String revision, String path, Path into) throws IOException, InterruptedException {
        Process git = new ProcessBuilder("git", "show", revision + ":" + path)
            .redirectOutput(into.toFile())
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start();
        return git.waitFor() == 0 && Files.size(into) > 0;
    }

    static String sheetName(String name) {
        return name.replaceAll("[^A-Za-z0-9._-]+", "_") + ".png";
    }

    /** Writes the sheet of one test method; returns what changed from Before, column by column. */
    static String writeSheet(
        Path sheet, List<Shot> shots, List<String> columns, Path out, String base, Fonts fonts
    ) throws IOException {
        // A column with none of this test's pictures (another test's label) is left out.
        List<String> shown = new ArrayList<>();
        for (String column : columns) {
            if (column.equals(BEFORE)
                || shots.stream().anyMatch(it -> Files.exists(out.resolve(column).resolve(it.file())))) {
                shown.add(column);
            }
        }
        int count = shown.size();
        BufferedImage[][] cells = new BufferedImage[shots.size()][count];
        String[][] notes = new String[shots.size()][count];
        int[] changed = new int[count];
        for (int r = 0; r < shots.size(); r++) {
            for (int c = 0; c < count; c++) {
                Path file = out.resolve(shown.get(c)).resolve(shots.get(r).file());
                cells[r][c] = Files.exists(file) ? argb(ImageIO.read(file.toFile())) : null;
            }
            BufferedImage before = cells[r][0];
            for (int c = 0; c < count; c++) {
                if (cells[r][c] == null) {
                    notes[r][c] = c == 0 ? "new: no reference image" : "not drawn";
                } else if (c == 0) {
                    notes[r][c] = "";
                } else if (before == null) {
                    notes[r][c] = "new";
                } else if (same(before, cells[r][c])) {
                    notes[r][c] = "same as before";
                } else {
                    notes[r][c] = "changed";
                    changed[c]++;
                }
            }
        }
        List<String> summary = new ArrayList<>();
        for (int c = 1; c < count; c++) {
            summary.add(shown.get(c) + ": "
                + (changed[c] == 0 ? "same as before" : "changed in " + changed[c] + " of " + shots.size()));
        }

        int cellWidth = Stream.of(cells).flatMap(Stream::of).filter(it -> it != null)
            .mapToInt(BufferedImage::getWidth).max().orElse(0);
        int line = fonts.lineHeight();
        int[][] spans = new int[shots.size()][];
        int height = MARGIN + 3 * line + GAP + line + GAP / 2;
        for (int r = 0; r < shots.size(); r++) {
            spans[r] = crop(cells[r]);
            height += line + GAP / 2 + (spans[r][1] - spans[r][0]) + line + GAP;
        }
        height += MARGIN - GAP;
        int width = MARGIN * 2 + count * cellWidth + (count - 1) * GAP;
        int textWidth = width - 2 * MARGIN;

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(PAGE);
        g.fillRect(0, 0, width, height);

        Shot first = shots.get(0);
        int y = MARGIN;
        text(g, fonts.bold(), TEXT, first.method(), MARGIN, y, textWidth);
        y += line;
        text(g, fonts.regular(), GREY, first.simpleClass() + " in " + first.module(), MARGIN, y, textWidth);
        y += line;
        text(g, fonts.regular(), TEXT, String.join(", ", summary), MARGIN, y, textWidth);
        y += line + GAP;
        for (int c = 0; c < count; c++) {
            String title = c == 0 ? BEFORE + " (" + base + ")" : shown.get(c);
            text(g, fonts.bold(), TEXT, title, MARGIN + c * (cellWidth + GAP), y, cellWidth);
        }
        y += line + GAP / 2;

        for (int r = 0; r < shots.size(); r++) {
            text(g, fonts.regular(), GREY, describe(shots.get(r).variant()), MARGIN, y, textWidth);
            y += line + GAP / 2;
            int top = spans[r][0];
            int shownHeight = spans[r][1] - top;
            for (int c = 0; c < count; c++) {
                int x = MARGIN + c * (cellWidth + GAP);
                BufferedImage cell = cells[r][c];
                int rows = cell == null ? 0 : Math.min(shownHeight, cell.getHeight() - top);
                if (rows > 0) {
                    g.drawImage(cell.getSubimage(0, top, cell.getWidth(), rows), x, y, null);
                    g.setColor(EDGE);
                    g.drawRect(x - 1, y - 1, cell.getWidth() + 1, rows + 1);
                }
                String note = notes[r][c];
                text(g, fonts.regular(), note.equals("changed") ? TEXT : GREY, note, x, y + shownHeight + 4, cellWidth);
            }
            y += shownHeight + line + GAP;
        }
        g.dispose();
        ImageIO.write(image, "png", sheet.toFile());
        return String.join(", ", summary);
    }

    /** "Light, minimal" from "Light,Minimal"; the default colors go unsaid. */
    static String describe(String variant) {
        List<String> words = new ArrayList<>();
        for (String part : variant.split(",")) {
            if (!part.isEmpty() && !part.equals("Default")) {
                words.add(words.isEmpty() ? part : part.toLowerCase(Locale.US));
            }
        }
        return String.join(", ", words);
    }

    /**
     * The rows to show of a variant's pictures: from the first one any of them drew on, in another
     * color than the page's, to the last one above the navigation bar, with a little of the page
     * around.
     */
    static int[] crop(BufferedImage[] row) {
        int top = Integer.MAX_VALUE;
        int bottom = -1;
        int height = Integer.MAX_VALUE;
        for (BufferedImage image : row) {
            if (image == null) {
                continue;
            }
            int background = mostCommon(image);
            int end = pageEnd(image, background);
            height = Math.min(height, end);
            for (int y = 0; y < end; y++) {
                if (drawnOn(image, y, background)) {
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        if (bottom < 0) {
            return new int[] {0, height == Integer.MAX_VALUE ? 1 : height};
        }
        return new int[] {Math.max(0, top - MARGIN), Math.min(height, bottom + 1 + MARGIN)};
    }

    /**
     * Where the page ends: above the navigation bar Paparazzi draws with the system bars, a band
     * across the bottom under some empty page. A taller band, as with a bottom bar on it, or one
     * with no gap above, is kept whole.
     */
    static int pageEnd(BufferedImage image, int background) {
        int height = image.getHeight();
        int y = height;
        while (y > 0 && bandRow(image, y - 1, background)) {
            y--;
        }
        int band = height - y;
        boolean gapAbove = y > 0 && !drawnOn(image, y - 1, background);
        return band >= NAV_BAR_MIN && band <= NAV_BAR_MAX && gapAbove ? y : height;
    }

    /** A row of a band across the picture: the page's color in at most 2% of it (an icon's edge). */
    static boolean bandRow(BufferedImage image, int y, int background) {
        int page = 0;
        for (int x = 0; x < image.getWidth(); x++) {
            if (image.getRGB(x, y) == background) {
                page++;
            }
        }
        return page * 50 <= image.getWidth();
    }

    /** The page's color: the most common one. */
    static int mostCommon(BufferedImage image) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (int y = 0; y < image.getHeight(); y += 4) {
            for (int x = 0; x < image.getWidth(); x += 4) {
                counts.merge(image.getRGB(x, y), 1, Integer::sum);
            }
        }
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
    }

    static boolean drawnOn(BufferedImage image, int y, int background) {
        for (int x = 0; x < image.getWidth(); x++) {
            if (image.getRGB(x, y) != background) {
                return true;
            }
        }
        return false;
    }

    static boolean same(BufferedImage a, BufferedImage b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
            return false;
        }
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    static BufferedImage argb(BufferedImage image) {
        BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(image, 0, 0, null);
        g.dispose();
        return copy;
    }

    /** Draws text from its top-left corner, cut with "…" to fit. */
    static void text(Graphics2D g, Font font, Color color, String text, int x, int y, int maxWidth) {
        if (text.isEmpty()) {
            return;
        }
        g.setFont(font);
        g.setColor(color);
        String shown = text;
        while (shown.length() > 1 && g.getFontMetrics().stringWidth(shown) > maxWidth) {
            shown = shown.substring(0, shown.length() - 2) + "…";
        }
        g.drawString(shown, x, y + g.getFontMetrics().getAscent());
    }

    static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.delete(path);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
    }

    /** The app's own font, JetBrains Mono, from the repository; the JDK's monospace otherwise. */
    record Fonts(Font regular, Font bold, int lineHeight) {
        static final Path DIR = Path.of("shared/ui/core/src/main/res/font");

        static Fonts load() {
            return new Fonts(
                read("jetbrainsmono_regular.ttf", Font.PLAIN),
                read("jetbrainsmono_bold.ttf", Font.BOLD),
                24
            );
        }

        static Font read(String file, int style) {
            try {
                return Font.createFont(Font.TRUETYPE_FONT, DIR.resolve(file).toFile()).deriveFont(16f);
            } catch (IOException | FontFormatException e) {
                return new Font(Font.MONOSPACED, style, 16);
            }
        }
    }
}
