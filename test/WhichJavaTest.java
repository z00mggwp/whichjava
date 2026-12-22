import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Needs no test library: java -cp build WhichJavaTest */
public final class WhichJavaTest {
    static int failed;
    static String output;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) {
            failed++;
            System.out.println(output);
        }
    }

    static byte[] cls(int major, int minor) {
        return new byte[] {(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE, (byte) (minor >> 8), (byte) minor, 0, (byte) major, 0, 1};
    }

    static byte[] zip(Object... nameAndData) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(bytes);
        for (int i = 0; i < nameAndData.length; i += 2) {
            z.putNextEntry(new ZipEntry((String) nameAndData[i]));
            z.write((byte[]) nameAndData[i + 1]);
            z.closeEntry();
        }
        z.close();
        return bytes.toByteArray();
    }

    static File file(File dir, String name, byte[] data) throws Exception {
        File f = new File(dir, name);
        f.getParentFile().mkdirs();
        OutputStream out = new FileOutputStream(f);
        out.write(data);
        out.close();
        return f;
    }

    static int run(int current, List<WhichJava.Installed> installed, String... args) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream p = new PrintStream(bytes, true, "UTF-8");
        int code = WhichJava.run(args, p, p, current, installed);
        output = bytes.toString("UTF-8");
        return code;
    }

    static boolean says(String text) {
        return output.contains(text);
    }

    public static void main(String[] args) throws Exception {
        File dir = File.createTempFile("whichjava", "");
        dir.delete();
        dir.mkdirs();
        List<WhichJava.Installed> none = Collections.emptyList();

        check("versions", WhichJava.number("1.8.0_402") == 8 && WhichJava.number("21.0.2") == 21 && WhichJava.number("25-ea") == 25
                && WhichJava.number("1.8") == 8 && WhichJava.number("x") == 0);

        String jar = file(dir, "app 1.jar", zip("a/A.class", cls(52, 0), "a/B.class", cls(65, 0), "a/x.txt", new byte[9])).getPath();
        check("too old", run(17, none, jar) == 1 && says("app 1.jar: needs Java 21 or newer") && says("65.0, seen in a/B.class")
                && says("You have Java 17 here. That is too old.") && says("Get Java 21"));
        check("enough", run(21, none, jar) == 0 && says("That is enough"));

        File jdk = new File(dir, "jdk21");
        file(jdk, "release", "IMPLEMENTOR=\"x\"\nJAVA_VERSION=\"21.0.2\"\n".getBytes("UTF-8"));
        file(jdk, "bin/java", new byte[0]);
        File jdk25 = new File(dir, "jdk25");
        file(jdk25, "release", "JAVA_VERSION=\"25\"\n".getBytes("UTF-8"));
        file(jdk25, "bin/java.exe", new byte[0]);
        file(dir, "broken/release", "JAVA_VERSION=\"\\u00zz\"".getBytes("UTF-8"));
        List<WhichJava.Installed> two = WhichJava.installed(Arrays.asList(jdk25, jdk, jdk, new File(dir, "broken"), new File(dir, "no")));
        check("installed ones", two.size() == 2 && two.get(0).java == 21 && two.get(1).java == 25);
        check("the oldest that is enough", run(17, two, jar) == 1 && says("Java 21.0.2 is installed") && says(two.get(0).program().getPath()) && says(jar));

        String mr = file(dir, "mr.jar", zip("A.class", cls(52, 0), "module-info.class", cls(53, 0), "META-INF/versions/21/A.class", cls(65, 0))).getPath();
        check("classes for newer versions do not count", run(8, none, mr) == 0 && says("needs Java 8"));

        byte[] inner = zip("net/minecraft/Main.class", cls(69, 0));
        String server = file(dir, "server.jar", zip("Main.class", cls(52, 0), "META-INF/versions/1.21/server.jar", inner)).getPath();
        check("jars inside jars", run(21, none, server) == 1 && says("needs Java 25") && says("server.jar > net/minecraft/Main.class"));

        check("preview", run(21, none, file(dir, "P.class", cls(65, 65535)).getPath()) == 0 && says("--enable-preview"));
        check("very old", run(8, none, file(dir, "O.class", cls(46, 0)).getPath()) == 0 && says("needs Java 1.2"));
        check("no classes", run(8, none, file(dir, "r.jar", zip("a.png", new byte[3])).getPath()) == 0 && says("no Java classes"));
        check("not a jar", run(8, none, file(dir, "bad.jar", new byte[] {1, 2, 3}).getPath()) == 2 && says("damaged"));
        check("missing file", run(8, none, new File(dir, "nothing.jar").getPath()) == 2 && says("no such file"));

        File mods = new File(dir, "mods");
        file(mods, "a.jar", zip("A.class", cls(61, 0)));
        file(mods, "b.jar", zip("B.class", cls(65, 0)));
        file(mods, "notes.txt", new byte[1]);
        check("a folder", run(17, none, mods.getPath()) == 1 && says("a.jar: needs Java 17") && says("b.jar: needs Java 21"));
        check("a folder without jars", run(17, none, jdk.getPath()) == 2);
        check("the list", run(17, two) == 0 && says("Java 17 runs") && says("21.0.2") && says("jdk25"));

        List<WhichJava.Installed> real = WhichJava.installed(WhichJava.places(System.getenv(), System.getProperty("user.home")));
        boolean self = false;
        for (WhichJava.Installed i : real) {
            self |= i.java == WhichJava.currentJava();
        }
        output = "found: " + real.size();
        check("the running Java is in the list", self || WhichJava.currentJava() == 8);

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all tests passed");
    }
}
