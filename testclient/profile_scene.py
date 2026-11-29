#!/usr/bin/env python3
"""Run one hardware scene profile in an existing launcher instance and collect the results.

The instance must already launch Java 8 with the SceneProfile JVM properties
(see testclient/scene-profile.md). This script restores a pristine save and the
instance option files, installs the test JAR, starts the launcher, attaches Java
Flight Recorder to the client once the scene has settled, and gathers the report,
screenshot, recording and its summary into OUTPUT/LABEL.
"""
import argparse, glob, os, re, shutil, subprocess, sys, time

ap = argparse.ArgumentParser()
ap.add_argument("--jar", required=True)
ap.add_argument("--label", required=True)
ap.add_argument("--instance", required=True, help="launcher instance directory (contains minecraft/ or .minecraft/)")
ap.add_argument("--launch", required=True, help="launcher command, e.g. 'prismlauncher.exe -l NAME'")
ap.add_argument("--save", default="vandor-perf-bench")
ap.add_argument("--pristine", required=True, help="pristine copy of the save")
ap.add_argument("--options", required=True, help="directory with pristine options*.txt")
ap.add_argument("--reprolab", required=True, help="the -Dvandorlabs.reprolab directory the instance uses")
ap.add_argument("--output", required=True)
ap.add_argument("--java-home", default=os.environ.get("JAVA_HOME", ""))
ap.add_argument("--jfr", action="store_true", help="also attach Java Flight Recorder (Java 8u262+ runtimes)")
ap.add_argument("--jfr-seconds", type=int, default=51)
ap.add_argument("--summary-tool", default="", help="classpath containing JfrSceneSummary")
ap.add_argument("--mcp", default="", help="MCP snapshot zip for method names")
ap.add_argument("--timeout", type=int, default=1500, help="overall seconds before the client is stopped")
ap.add_argument("--stall", type=int, default=300, help="seconds without log output before the client is stopped")
a = ap.parse_args()

game = next(p for p in (os.path.join(a.instance, "minecraft"), os.path.join(a.instance, ".minecraft")) if os.path.isdir(p))
out = os.path.join(a.output, a.label)
if os.path.exists(out):
    sys.exit("output exists: " + out)
os.makedirs(out)

def log(msg):
    print(time.strftime("%H:%M:%S"), msg, flush=True)

# Pristine save, options and a single Vandor Labs JAR.
save = os.path.join(game, "saves", a.save)
shutil.rmtree(save, ignore_errors=True)
shutil.copytree(a.pristine, save)
for name in ("options.txt", "optionsof.txt", "optionsshaders.txt"):
    src = os.path.join(a.options, name)
    if os.path.isfile(src):
        shutil.copy2(src, os.path.join(game, name))
for jar in glob.glob(os.path.join(game, "mods", "vandorlabs*.jar")):
    os.remove(jar)
shutil.copy2(a.jar, os.path.join(game, "mods", "vandorlabs-bench.jar"))
shutil.rmtree(a.reprolab, ignore_errors=True)
os.makedirs(a.reprolab)

latest = os.path.join(game, "logs", "latest.log")
started = time.time()
log("launching " + a.label)
# Detach the launcher: a launcher that keeps running must not hold this script's output open.
subprocess.Popen(a.launch, shell=True, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                 creationflags=getattr(subprocess, "DETACHED_PROCESS", 0) | getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0))

def client_pid():
    """The launcher-started client is the javaw whose command line names this instance."""
    r = subprocess.run(["powershell", "-NoProfile", "-Command",
        "Get-CimInstance Win32_Process -Filter \"name='javaw.exe'\" | ? { $_.CommandLine -like '*%s*' } | %% ProcessId" % os.path.basename(os.path.normpath(a.instance))],
        capture_output=True, text=True)
    ids = r.stdout.split()
    return ids[0] if ids else None

pid = None
last_growth = time.time()
jfr = os.path.join(out, a.label + ".jfr")
result = None
offset = 0
while time.time() - started < a.timeout:
    time.sleep(2)
    if not os.path.isfile(latest) or os.path.getmtime(latest) < started:
        if time.time() - started > a.stall + 120:
            result = "STALL before log"
            break
        continue
    if os.path.getsize(latest) != offset:
        last_growth = time.time()
    elif time.time() - last_growth > a.stall:
        result = "STALL (no log output for %d s)" % a.stall
        break
    with open(latest, encoding="utf-8", errors="replace") as f:
        f.seek(offset)
        chunk = f.read()
        offset = f.tell()
    for line in chunk.splitlines():
        if "scene-profile" in line or "Exception in" in line and "Client thread" in line:
            log(line.split("]: ", 1)[-1][:240])
        m = re.search(r"scene-profile settled pid=(\d+)", line)
        if m and pid is None:
            pid = m.group(1)
        if m and a.jfr:
            jcmd = os.path.join(a.java_home, "bin", "jcmd")
            r = subprocess.run([jcmd, pid, "JFR.start", "name=scene", "settings=profile",
                                "duration=%ds" % a.jfr_seconds, "filename=" + jfr], capture_output=True, text=True)
            log("jcmd: " + (r.stdout + r.stderr).strip().replace("\n", " | ")[:300])
        if "scene-profile PASS" in line or "scene-profile FAIL" in line:
            result = line
        if "---- Minecraft Crash Report ----" in line:
            result = "CRASH"
    if result:
        break
else:
    result = "TIMEOUT"

if not result or "PASS" not in result:
    stuck = pid or client_pid()
    if stuck:
        with open(os.path.join(out, "threads.txt"), "w", encoding="utf-8") as f:
            subprocess.run([os.path.join(a.java_home, "bin", "jcmd"), stuck, "Thread.print"], stdout=f, stderr=subprocess.STDOUT, timeout=60)
        subprocess.run(["taskkill", "/F", "/PID", stuck], capture_output=True)
        pid = None

# Give the client time to exit by itself, then stop it.
deadline = time.time() + 90
while pid and time.time() < deadline:
    r = subprocess.run(["tasklist", "/FI", "PID eq " + pid], capture_output=True, text=True)
    if pid not in r.stdout:
        break
    time.sleep(2)
else:
    if pid:
        subprocess.run(["taskkill", "/F", "/PID", pid], capture_output=True)

for f in glob.glob(os.path.join(a.reprolab, "**", "*"), recursive=True):
    if os.path.isfile(f):
        shutil.copy2(f, out)
shutil.copy2(latest, os.path.join(out, "latest.log"))
if os.path.isfile(jfr) and a.summary_tool:
    java = os.path.join(a.java_home, "bin", "java")
    cp = a.summary_tool + os.pathsep + os.path.join(a.java_home, "jre", "lib", "jfr.jar")
    with open(os.path.join(out, "jfr-summary.txt"), "w", encoding="utf-8") as f:
        subprocess.run([java, "-cp", cp, "com.vandorlabs.client.JfrSceneSummary", jfr] + ([a.mcp] if a.mcp else []), stdout=f, stderr=subprocess.STDOUT)
summarizer = os.path.join(os.path.dirname(os.path.abspath(__file__)), "summarize_stacks.py")
for stacks in sorted(glob.glob(os.path.join(out, "stacks-*.txt"))):
    with open(stacks[:-4] + "-summary.txt", "w", encoding="utf-8") as f:
        subprocess.run([sys.executable, summarizer, stacks] + (["--mcp", a.mcp] if a.mcp else []), stdout=f, stderr=subprocess.STDOUT)
log("result: " + str(result).split("]: ", 1)[-1])
log("output: " + out)
sys.exit(0 if result and "PASS" in result else 1)
