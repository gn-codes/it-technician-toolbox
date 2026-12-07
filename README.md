# IT Technician Toolbox

A Windows desktop utility written in Java (Swing) that brings common IT support checks into one
easy-to-navigate window. It is a portfolio project that demonstrates Java desktop development and
practical IT support knowledge.

**Read-only by design.** The toolbox only reads information. It never changes network settings,
deletes files, edits the system configuration or runs repair commands.

**Local only.** It uses local diagnostics. There are no external APIs, no cloud services and no database.

## Features

| Module | What it does |
|---|---|
| **PC Information** | Computer name, Windows version, processor, memory, storage per drive (with a low-space warning), and an optional detailed `systeminfo` report. |
| **Network Diagnostics** | IP configuration (`ipconfig /all`), ping, DNS lookup (`nslookup` plus the system resolver), and a step-by-step internet connectivity check. |
| **Troubleshooting Tools** | Ten read-only checks (network adapters, default gateway reachability, key network services, proxy, firewall state, active connections, routing table, disk space, memory usage, top memory-using processes) with suggested next steps when a problem is found. Also a written *Common Issues Guide* (nothing in it is executed). |
| **Diagnostic Reports** | Every result is added to a session report automatically. Save the report (or a single output) as a readable `.txt` file that includes the date and time. |

Other behaviour:

- Clear **success / warning / failure / error** messages for every check.
- Handles missing commands, timeouts, missing permissions (it tells you when administrator rights are needed), unexpected output and invalid input without crashing.
- Commands run on a background thread, so the window never freezes.
- User input (host names and IP addresses) is validated, and commands are started with an argument list rather than a shell string.

## Prerequisites

- **Windows 10 or 11** (the command-based tools use Windows commands; on other systems they report "not supported" instead of failing silently).
- **JDK 21** (for example [Eclipse Temurin 21](https://adoptium.net/)). `java` and `javac` must be on your `PATH`.

Check your setup:

```
java -version
javac -version
```

## Build and run

### Option 1: the included scripts (Windows)

```
build.bat     (compiles the code and creates dist\ITTechnicianToolbox.jar)
run.bat       (starts the app; builds it first if needed)
```

### Option 2: manual commands

From the project folder:

```
mkdir out
dir /s /b src\*.java > sources.txt
javac --release 21 -encoding UTF-8 -d out @sources.txt
java -cp out com.ittoolbox.Main
```

### Option 3: VS Code

Install the *Extension Pack for Java*, open this folder, open `src/com/ittoolbox/Main.java` and choose **Run**.

If Windows says a downloaded file is blocked, right-click it, choose *Properties*, tick *Unblock*, or run
`Get-ChildItem -Recurse | Unblock-File` in PowerShell from the project folder.

## Project structure

```
src/com/ittoolbox/
  Main.java                  application entry point
  core/                      command runner (ProcessBuilder), results, report session, report writer
  services/                  PC info, network, troubleshooting, input validation, guidance text
  ui/                        Swing window and one panel per module
test/
  com/ittoolbox/             plain-Java test runner and a GUI smoke test (no test framework needed)
  mockbin/                   mock Windows commands used to test on Linux/macOS
  run-tests.sh               runs the automated tests
build.bat, run.bat           Windows build and start scripts
```

## Tests

The tests need no extra libraries. They check input validation, command handling (success, failure,
missing command, timeout, permission, huge output), parsing of ping/DNS output, the connectivity
logic, every troubleshooting check, and saving reports.

On Linux or macOS (bash), mock versions of the Windows commands in `test/mockbin` simulate Windows output:

```
./test/run-tests.sh
```

On Windows the tests can be run from Git Bash or WSL. The GUI smoke test (`GuiSmokeTest`) needs a display
(for example `xvfb-run` on Linux). The `toolbox.assumeWindows` system property exists only so the tests can
simulate Windows.

## Privacy note

Saved reports can contain personal and network details (computer name, IP and MAC addresses, and with
*Detailed System Info* also the registered owner). Review a report before sharing it. The `.gitignore`
excludes saved reports so they are not committed by accident.

## Known limitations

- **Windows only for real results.** On other systems, command-based tools report "not supported".
- **English Windows is expected.** Some output is interpreted by text (for example "Default Gateway", `nslookup` answers). On other display languages, the verdict may fall back to the exit code or the system resolver, and a result can be less precise.
- **"Key network services" checks only whether a service is running.** Some services (for example *Network Location Awareness*) are set to *Manual* and are normally stopped, so a STOPPED status there is not necessarily a problem.
- **Elevated permissions.** Some checks (for example Windows Firewall state) may need the app to run as administrator. The app tells you when that is the case; it never elevates itself.
- **Detailed System Info** (`systeminfo`) can take 10 to 30 seconds.
- **Connectivity check.** It opens (and immediately closes) TCP connections to `1.1.1.1` and `www.microsoft.com` on port 443 to test the connection. No data is sent. A firewall or proxy can cause a warning even when browsing works.
- **No history.** Results exist only for the current session unless you save a report.
