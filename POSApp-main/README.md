# JavaPOS

JavaPOS is a desktop point-of-sale application built with Java Swing and SQLite.
It includes product management, cashier checkout, inventory tracking, refunds,
sales history, closeout summaries, backup/restore tools, and an optional browser UI.

## Requirements

- JDK 16 or newer
- Apache Ant, if you want to use the NetBeans build targets

The SQLite JDBC driver is already included in `lib/`.

## Build

From this directory:

```sh
ant clean jar
```

If Ant is not installed, you can still compile the source directly:

```sh
javac -cp lib/sqlite-jdbc-3.49.1.0.jar -d /tmp/javapos-classes src/*.java
```

## Windows Installer

`build-installer-msi.bat` (MSI) and `build-installer.bat` (EXE) package the app
with `jpackage`, which needs WiX Toolset 3.x. WiX is not stored in the repo:
either install it and put it on `PATH`, or download
[wix314-binaries.zip](https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip)
and extract it to `tools\wix314\`, where the scripts look first. The GitHub
"Build JavaPOS MSI" workflow downloads it automatically.

## Tests

The JUnit 5 suite covers checkout totals and VAT, stock reservation, refunds,
user accounts and passwords, login throttling, and the web API over real HTTP.
Each test uses its own temporary database, so your store data is never touched.
JUnit is included in `lib/test/`, so nothing needs installing:

```sh
./run-tests.sh        # Linux / macOS
run-tests.bat         # Windows
```

Tests live in `test/` and run automatically on GitHub for every push
(`.github/workflows/tests.yml`). The MSI build also runs them first.

## Run

After building with Ant:

```sh
java -cp "dist/JavaPOS.jar:lib/sqlite-jdbc-3.49.1.0.jar" JavaPOS
```

On Windows, use `;` instead of `:` in the classpath.

## First Login

Fresh databases are seeded with temporary accounts:

- `admin` / `admin123`
- `cashier` / `cashier123`

Both accounts are forced to change their password on first login.

## Local Data

The SQLite database is stored outside the project folder:

- Windows: `%LOCALAPPDATA%\JavaPOS\javapos.db`
- Other platforms: `~/.javapos/javapos.db`

This keeps sales and inventory data separate from source code and build output.
