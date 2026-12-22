import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Tells which Java a jar or class file needs, and which of the installed ones can run it. Compiled for Java 8. */
public final class WhichJava {
    static final String VERSION = "0.1.0";
    private static final Pattern MULTI_RELEASE = Pattern.compile("META-INF/versions/\\d+/.*");
    private static final int MAX_DEPTH = 4;

    /** The newest class file that was seen. */
    static final class Need {
        int major;
        boolean preview;
        String where;

        void see(int major, boolean preview, String where) {
            if (major > this.major || major == this.major && preview && !this.preview) {
                this.major = major;
                this.preview = preview;
                this.where = where;
            }
        }

        int java() {
            return major - 44;
        }
    }

    static final class Installed implements Comparable<Installed> {
        final int java;
        final String version;
        final File home;

        Installed(int java, String version, File home) {
            this.java = java;
            this.version = version;
            this.home = home;
        }

        File program() {
            File exe = new File(home, "bin/java.exe");
            return exe.isFile() ? exe : new File(home, "bin/java");
        }

        @Override
        public int compareTo(Installed o) {
            return java != o.java ? Integer.compare(java, o.java) : home.compareTo(o.home);
        }
    }

    private WhichJava() {
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err, currentJava(), installed(places(System.getenv(), System.getProperty("user.home")))));
    }

    /** Returns 0 when the running Java is new enough, 1 when it is not, 2 when something could not be read. */
    static int run(String[] args, PrintStream out, PrintStream err, int current, List<Installed> installed) {
        List<File> files = new ArrayList<File>();
        boolean list = args.length == 0;
        for (String a : args) {
            if (a.equals("--help") || a.equals("-h")) {
                out.println("Usage: java -jar whichjava.jar [JAR, CLASS FILE OR FOLDER ...]");
                out.println("Tells which Java it needs, and which of the installed ones can run it.");
                out.println("Without a file: lists the installed ones.");
                return 0;
            }
            if (a.equals("--version")) {
                out.println(VERSION);
                return 0;
            }
            File f = new File(a);
            if (f.isDirectory()) {
                File[] inside = f.listFiles();
                if (inside == null) {
                    err.println("cannot read the folder " + f);
                    return 2;
                }
                Arrays.sort(inside);
                int before = files.size();
                for (File i : inside) {
                    if (i.isFile() && isArchive(i.getName())) {
                        files.add(i);
                    }
                }
                if (files.size() == before) {
                    err.println("there is no .jar in " + f);
                    return 2;
                }
            } else {
                files.add(f);
            }
        }
        if (list) {
            printInstalled(out, installed, current);
            return 0;
        }

        int code = 0;
        Need most = new Need();
        File mostFile = null;
        for (File f : files) {
            Need need = new Need();
            try {
                read(f, need);
            } catch (IOException e) {
                err.println(f + ": " + (e.getMessage() == null ? e.toString() : e.getMessage()));
                code = 2;
                continue;
            } catch (IllegalArgumentException e) { // names in an old encoding
                err.println(f + ": " + e.getMessage());
                code = 2;
                continue;
            }
            if (need.major == 0) {
                out.println(f.getName() + ": has no Java classes in it");
                continue;
            }
            out.println(f.getName() + ": needs " + name(need.java()) + (need.java() > 0 ? " or newer" : "")
                    + (need.preview ? ", with --enable-preview and exactly this version" : ""));
            out.println("    class file version " + need.major + ".0, seen in " + need.where);
            if (need.major > most.major) {
                most = need;
                mostFile = f;
            }
        }
        if (mostFile == null) {
            return code;
        }

        int wanted = most.java();
        out.println();
        if (current >= wanted) {
            out.println("You have Java " + current + " here. That is enough.");
            return code;
        }
        out.println("You have Java " + current + " here. That is too old.");
        Installed best = null;
        for (Installed i : installed) {
            if (i.java >= wanted && (best == null || i.java < best.java)) {
                best = i;
            }
        }
        if (best != null) {
            out.println("But Java " + best.version + " is installed. Start it with:");
            out.println("    \"" + best.program() + "\" -jar \"" + mostFile + "\"");
        } else {
            out.println("No newer one was found on this computer. Get Java " + advice(wanted) + ", for example from https://adoptium.net");
        }
        return code == 0 ? 1 : code;
    }

    private static void printInstalled(PrintStream out, List<Installed> installed, int current) {
        out.println("Java " + current + " runs when you type \"java\" here.");
        for (Installed i : installed) {
            out.println(String.format(Locale.ROOT, "%4d   %-14s %s", i.java, i.version, i.home));
        }
        if (installed.isEmpty()) {
            out.println("No others were found.");
        }
    }

    static String name(int java) {
        return java < 1 ? "an unknown Java" : java < 5 ? "Java 1." + java : "Java " + java;
    }

    /** Versions with long support are the ones to download. */
    static int advice(int wanted) {
        for (int lts : new int[] {8, 11, 17, 21, 25}) {
            if (lts >= wanted) {
                return lts;
            }
        }
        return wanted;
    }

    static boolean isArchive(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".jar") || n.endsWith(".war") || n.endsWith(".ear");
    }

    static void read(File file, Need need) throws IOException {
        if (!file.isFile()) {
            throw new IOException("there is no such file");
        }
        InputStream in = new FileInputStream(file);
        try {
            if (file.getName().endsWith(".class")) {
                readClass(in, file.getName(), need);
            } else if (readArchive(in, "", 0, need) == 0) {
                throw new IOException("this is not a jar file, or it is damaged");
            }
        } finally {
            in.close();
        }
    }

    /** Returns the number of entries. */
    private static int readArchive(InputStream in, String prefix, int depth, Need need) throws IOException {
        ZipInputStream zip = new ZipInputStream(in);
        int entries = 0;
        for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
            entries++;
            String name = e.getName();
            if (name.endsWith(".class")) {
                // Classes for newer versions are left out by an older Java
                if (!MULTI_RELEASE.matcher(name).matches() && !name.endsWith("module-info.class")) {
                    readClass(zip, prefix + name, need);
                }
            } else if (isArchive(name) && depth < MAX_DEPTH) {
                // Spring Boot, Minecraft servers and mods carry jars inside
                readArchive(zip, prefix + name + " > ", depth + 1, need);
            }
        }
        return entries;
    }

    private static void readClass(InputStream in, String where, Need need) throws IOException {
        byte[] head = new byte[8];
        int n = 0;
        while (n < 8) {
            int got = in.read(head, n, 8 - n);
            if (got < 0) {
                return;
            }
            n += got;
        }
        if ((head[0] & 255) != 0xCA || (head[1] & 255) != 0xFE || (head[2] & 255) != 0xBA || (head[3] & 255) != 0xBE) {
            return;
        }
        int minor = (head[4] & 255) << 8 | head[5] & 255;
        int major = (head[6] & 255) << 8 | head[7] & 255;
        need.see(major, minor == 65535 && major >= 55, where);
    }

    /** "1.8.0_402" is 8, "21.0.2" and "22-ea" are 21 and 22, anything else is 0. */
    static int number(String version) {
        Matcher m = Pattern.compile("(?:1\\.)?(\\d+).*").matcher(version.trim());
        return m.matches() ? Integer.parseInt(m.group(1)) : 0;
    }

    static int currentJava() {
        return number(System.getProperty("java.specification.version"));
    }

    static List<File> places(Map<String, String> env, String home) {
        List<File> parents = new ArrayList<File>();
        List<File> homes = new ArrayList<File>();
        for (String v : new String[] {"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) {
            String base = env.get(v);
            if (base != null) {
                for (String vendor : new String[] {"Java", "Eclipse Adoptium", "Eclipse Foundation", "AdoptOpenJDK", "Microsoft", "Zulu",
                        "Amazon Corretto", "BellSoft", "Semeru", "RedHat", "Programs/Eclipse Adoptium", "Programs/Microsoft"}) {
                    parents.add(new File(base, vendor));
                }
            }
        }
        for (String p : new String[] {"/usr/lib/jvm", "/usr/java", "/opt/java", "/opt/homebrew/opt", "/Library/Java/JavaVirtualMachines"}) {
            parents.add(new File(p));
        }
        if (home != null) {
            for (String p : new String[] {".sdkman/candidates/java", ".jdks", ".gradle/jdks", ".jabba/jdk", ".asdf/installs/java",
                    ".local/share/mise/installs/java", "scoop/apps", "Library/Java/JavaVirtualMachines"}) {
                parents.add(new File(home, p));
            }
        }
        for (File p : parents) {
            File[] inside = p.listFiles();
            if (inside != null) {
                for (File f : inside) {
                    homes.add(f);
                    homes.add(new File(f, "Contents/Home"));
                    homes.add(new File(f, "current"));
                    homes.add(new File(f, "libexec/openjdk.jdk/Contents/Home"));
                }
            }
        }
        for (Map.Entry<String, String> e : env.entrySet()) {
            if (e.getKey().startsWith("JAVA_HOME") && !e.getValue().isEmpty()) {
                homes.add(new File(e.getValue()));
            }
        }
        homes.add(new File(System.getProperty("java.home")));
        return homes;
    }

    static List<Installed> installed(List<File> homes) {
        Map<String, Installed> found = new TreeMap<String, Installed>();
        for (File h : homes) {
            try {
                File release = new File(h, "release");
                if (!release.isFile()) {
                    continue;
                }
                Properties p = new Properties();
                InputStream in = new FileInputStream(release);
                try {
                    p.load(in);
                } finally {
                    in.close();
                }
                String version = p.getProperty("JAVA_VERSION", "").replace("\"", "").trim();
                Installed i = new Installed(number(version), version, h.getCanonicalFile());
                if (i.java > 0 && i.program().isFile()) {
                    found.put(i.home.getPath(), i);
                }
            } catch (IOException e) {
                continue; // no right to read it, so it cannot be started either
            } catch (IllegalArgumentException e) {
                continue; // not a file that Java wrote
            }
        }
        List<Installed> list = new ArrayList<Installed>(found.values());
        Collections.sort(list);
        return list;
    }
}
