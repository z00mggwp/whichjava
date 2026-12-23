> **Note:** This project is no longer actively developed. The code and releases stay available.

# whichjava

[![CI](https://github.com/z00mggwp/whichjava/actions/workflows/ci.yml/badge.svg)](https://github.com/z00mggwp/whichjava/actions/workflows/ci.yml)

```text
java.lang.UnsupportedClassVersionError: ... has been compiled by a more recent version of the
Java Runtime (class file version 65.0), this version of the Java Runtime only recognizes ... up to 61.0
```

So which Java do you need, and is it already on your computer?

```console
$ java -jar whichjava.jar server.jar
server.jar: needs Java 21 or newer
    class file version 65.0, seen in META-INF/versions/1.21/server-1.21.jar > net/minecraft/server/Main.class

You have Java 17 here. That is too old.
But Java 21.0.2 is installed. Start it with:
    "C:\Program Files\Eclipse Adoptium\jdk-21.0.2\bin\java.exe" -jar "server.jar"
```

For apps, servers, plugins and Minecraft mods. It runs on Java 8 and newer, so it starts where the other program does not.

## Use

Download `whichjava.jar` from [Releases](https://github.com/z00mggwp/whichjava/releases/latest).

```sh
java -jar whichjava.jar app.jar          # what does it need?
java -jar whichjava.jar mods/            # every jar in a folder
java -jar whichjava.jar Main.class
java -jar whichjava.jar                  # which Javas are installed here?
```

The exit code is 0 when the Java you use is new enough, 1 when it is too old and 2 when a file could not be read.

## What it looks at

- The class files, also in jars inside the jar: Spring Boot, Minecraft servers and mods, `.war` and `.ear`
- In a multi-release jar, classes for newer versions do not count, because an older Java leaves them out
- Installed Javas: the usual folders on Windows, Linux and macOS, SDKMAN, IntelliJ, Gradle, asdf, mise, scoop and `JAVA_HOME`

It only reads. It never starts the jar, and it sends nothing anywhere.

**A limit:** the answer is the newest class file in the jar. A program can ask for more by itself, for example a mod that wants a certain Minecraft version. And a library that is never used can make the answer higher than needed.

| Class file | Java | | Class file | Java |
| --- | --- | --- | --- | --- |
| 52 | 8 | | 65 | 21 |
| 55 | 11 | | 67 | 23 |
| 61 | 17 | | 69 | 25 |

## Contributing

`sh build.sh` compiles, tests and makes the jar. No Maven, no Gradle, no libraries. See [CONTRIBUTING.md](CONTRIBUTING.md).

MIT license. Not affiliated with Oracle or Mojang.
