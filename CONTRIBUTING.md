# Contributing

You need a JDK from 11 to 25. `sh build.sh` does everything, also in Git Bash on Windows if you change `:` to `;` in the class path.

- The code must compile with `--release 8`. People run this because their Java is old.
- **A Java is not found on your computer?** Add its folder to `places()` and say in the pull request which installer puts it there.
- A change in behaviour needs a line in `test/WhichJavaTest.java`.
