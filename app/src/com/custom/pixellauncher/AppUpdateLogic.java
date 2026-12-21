package com.custom.pixellauncher;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java helper logic for LW Launcher's GitHub release auto-updater.
 * Kept free of Android framework dependencies so core parsing, version
 * comparison, URL safety checks, and release-note formatting can be tested
 * directly on a standard JDK.
 */
public final class AppUpdateLogic {

    private static final Pattern NUMBER_GROUP = Pattern.compile("(\\d+)");
    private static final Pattern BETA_TOKEN = Pattern.compile(
            "(^|[^a-z0-9])(alpha|beta|rc|pre-?release|unstable|preview|dev|nightly)([^a-z0-9]|$)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MARKDOWN_LINK = Pattern.compile("\\[([^\\]]+)]\\(([^)]+)\\)");
    private static final Pattern HEX_SHA256 = Pattern.compile("^[0-9a-fA-F]{64}$");

    private AppUpdateLogic() {}

    public static final class CautionExtraction {
        public final String bannerText;
        public final String remainingMarkdown;

        public CautionExtraction(String bannerText, String remainingMarkdown) {
            this.bannerText = bannerText;
            this.remainingMarkdown = remainingMarkdown;
        }
    }

    /**
     * Extracts numeric version components from a tag or versionName (e.g. "v6" -> [6],
     * "6.0-beta" -> [6, 0], "v5.1.2" -> [5, 1, 2]). Strips pre-release/build suffixes
     * starting at '-', '+', '_', or whitespace before scanning numbers.
     */
    public static int[] parseVersionNumbers(String raw) {
        if (raw == null) return new int[0];
        String s = raw.trim();
        if (s.isEmpty()) return new int[0];
        if (s.startsWith("v") || s.startsWith("V")) {
            s = s.substring(1).trim();
        }
        int cut = s.length();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '-' || c == '+' || c == '_' || Character.isWhitespace(c)) {
                cut = i;
                break;
            }
        }
        String core = s.substring(0, cut);
        List<Integer> nums = new ArrayList<>();
        Matcher m = NUMBER_GROUP.matcher(core);
        while (m.find()) {
            try {
                nums.add(Integer.parseInt(m.group(1)));
            } catch (NumberFormatException ignored) {
                nums.add(Integer.MAX_VALUE);
            }
        }
        int[] out = new int[nums.size()];
        for (int i = 0; i < nums.size(); i++) {
            out[i] = nums.get(i);
        }
        return out;
    }

    public static int compareVersionNumbers(int[] a, int[] b) {
        int max = Math.max(a.length, b.length);
        for (int i = 0; i < max; i++) {
            int va = i < a.length ? a[i] : 0;
            int vb = i < b.length ? b[i] : 0;
            if (va != vb) {
                return va < vb ? -1 : 1;
            }
        }
        return 0;
    }

    public static boolean isBetaOrPrereleaseText(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        return BETA_TOKEN.matcher(raw).find();
    }

    /**
     * Returns true if the remote GitHub release represents a newer build than
     * the installed versionName. Avoids nagging loops when the installed build
     * is e.g. "6.0-beta" and the remote release is tagged "v6" with "[BETA]" in
     * its title or prerelease=true.
     */
    public static boolean isUpdateNewer(
            String localVersionName,
            String remoteTag,
            String remoteTitle,
            boolean remotePrerelease) {
        int[] localNums = parseVersionNumbers(localVersionName);
        int[] remoteNums = parseVersionNumbers(remoteTag);
        if (remoteNums.length == 0) {
            remoteNums = parseVersionNumbers(remoteTitle);
        }
        if (remoteNums.length == 0 || localNums.length == 0) {
            return false;
        }
        int cmp = compareVersionNumbers(remoteNums, localNums);
        if (cmp > 0) {
            return true;
        }
        if (cmp < 0) {
            return false;
        }
        boolean localBeta = isBetaOrPrereleaseText(localVersionName);
        boolean remoteBeta = remotePrerelease
                || isBetaOrPrereleaseText(remoteTag)
                || isBetaOrPrereleaseText(remoteTitle);
        return localBeta && !remoteBeta;
    }

    /**
     * Restricts update API and APK downloads (and redirect targets) to HTTPS
     * GitHub hosts with no embedded userinfo.
     */
    public static boolean isAllowedDownloadUrl(String urlStr) {
        if (urlStr == null) return false;
        String trimmed = urlStr.trim();
        if (trimmed.isEmpty()) return false;
        try {
            URI uri = new URI(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!"https".equalsIgnoreCase(scheme)) return false;
            if (uri.getRawUserInfo() != null) return false;
            String h = host.toLowerCase(Locale.US);
            return h.equals("github.com")
                    || h.equals("api.github.com")
                    || h.endsWith(".github.com")
                    || h.endsWith(".githubusercontent.com");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Ranks candidate release asset filenames so versioned APK assets are
     * preferred over generic LW_Launcher.apk, while ignoring .aab/.idsig/other files.
     * Lower score is better; returns -1 if not a usable APK asset.
     */
    public static int scoreApkAssetName(String name) {
        if (name == null) return -1;
        String trimmed = name.trim();
        String lower = trimmed.toLowerCase(Locale.US);
        if (!lower.endsWith(".apk")) return -1;
        if (lower.startsWith("lw_launcher_v")) return 0;
        if (lower.equals("lw_launcher.apk")) return 1;
        if (lower.contains("lw_launcher")) return 2;
        return 3;
    }

    public static String extractExpectedSha256(String digestField) {
        if (digestField == null) return null;
        String trimmed = digestField.trim();
        if (trimmed.toLowerCase(Locale.US).startsWith("sha256:")) {
            String hex = trimmed.substring(7).trim();
            if (isValidSha256Hex(hex)) {
                return hex.toLowerCase(Locale.US);
            }
        }
        return null;
    }

    public static boolean isValidSha256Hex(String hex) {
        return hex != null && HEX_SHA256.matcher(hex.trim()).matches();
    }

    /**
     * Pulls a leading GitHub alert blockquote (e.g. > [!CAUTION]) out of release
     * markdown so the UI can show it in a dedicated highlighted banner.
     */
    public static CautionExtraction extractCautionBanner(
            String markdown,
            String title,
            boolean isPrerelease) {
        String body = markdown == null ? "" : markdown.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = body.split("\n", -1);
        int i = 0;
        while (i < lines.length && lines[i].trim().isEmpty()) {
            i++;
        }
        if (i < lines.length && lines[i].trim().startsWith(">")) {
            String firstTrim = lines[i].trim();
            String firstUpper = firstTrim.toUpperCase(Locale.US);
            if (firstUpper.contains("[!CAUTION]")
                    || firstUpper.contains("[!WARNING]")
                    || firstUpper.contains("[!IMPORTANT]")) {
                StringBuilder banner = new StringBuilder();
                int endIdx = i;
                while (endIdx < lines.length && lines[endIdx].trim().startsWith(">")) {
                    String stripped = lines[endIdx].trim().substring(1).trim();
                    String strippedUpper = stripped.toUpperCase(Locale.US);
                    if (strippedUpper.equals("[!CAUTION]")
                            || strippedUpper.equals("[!WARNING]")
                            || strippedUpper.equals("[!IMPORTANT]")) {
                        endIdx++;
                        continue;
                    }
                    stripped = stripInlineMarkdown(stripped);
                    if (stripped.isEmpty()) {
                        if (banner.length() > 0 && banner.charAt(banner.length() - 1) != '\n') {
                            banner.append('\n');
                        }
                    } else {
                        if (banner.length() > 0 && banner.charAt(banner.length() - 1) != '\n') {
                            banner.append(' ');
                        }
                        banner.append(stripped);
                    }
                    endIdx++;
                }
                while (endIdx < lines.length && (lines[endIdx].trim().isEmpty()
                        || lines[endIdx].trim().equals("---"))) {
                    endIdx++;
                }
                StringBuilder rest = new StringBuilder();
                for (int j = endIdx; j < lines.length; j++) {
                    if (rest.length() > 0) rest.append('\n');
                    rest.append(lines[j]);
                }
                String bannerText = banner.toString().trim();
                if (!bannerText.isEmpty()) {
                    return new CautionExtraction(bannerText, rest.toString().trim());
                }
            }
        }
        if (isPrerelease || isBetaOrPrereleaseText(title)) {
            return new CautionExtraction(
                    "Beta / pre-release build. Stability is not guaranteed.",
                    body.trim());
        }
        return new CautionExtraction(null, body.trim());
    }

    public static String stripInlineMarkdown(String line) {
        if (line == null) return "";
        String s = MARKDOWN_LINK.matcher(line).replaceAll("$1");
        s = s.replace("**", "").replace("__", "").replace("`", "");
        if (s.startsWith("* ") || s.startsWith("- ")) {
            s = "\u2022 " + s.substring(2).trim();
        }
        return s.trim();
    }

    public static String formatReleaseNotes(String markdown) {
        if (markdown == null || markdown.trim().isEmpty()) {
            return "No release notes provided.";
        }
        String normalized = markdown.replace("\r\n", "\n").replace("\r", "\n");
        String[] lines = normalized.split("\n", -1);
        StringBuilder out = new StringBuilder();
        boolean lastBlank = true;
        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.equals("---") || trimmed.equals("***")) {
                continue;
            }
            if (trimmed.isEmpty()) {
                if (!lastBlank && out.length() > 0) {
                    out.append('\n');
                    lastBlank = true;
                }
                continue;
            }
            String clean;
            if (trimmed.startsWith("#")) {
                int h = 0;
                while (h < trimmed.length() && trimmed.charAt(h) == '#') h++;
                clean = stripInlineMarkdown(trimmed.substring(h).trim());
            } else if (trimmed.startsWith(">")) {
                clean = stripInlineMarkdown(trimmed.substring(1).trim());
            } else {
                clean = stripInlineMarkdown(trimmed);
            }
            if (clean.isEmpty()) continue;
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(clean);
            lastBlank = false;
        }
        String result = out.toString().trim();
        return result.isEmpty() ? "No release notes provided." : result;
    }

    public static String formatBytes(long bytes) {
        if (bytes < 0) return "0 B";
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0));
    }
}
