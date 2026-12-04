#!/usr/bin/env python3
"""Builds MellowClock with the real alarm sounds, which are private and never committed.

The public repo ships placeholder sounds, and CI builds and tests with those. This script runs
only on the owner's Mac. It:
  1. exports the current commit (git archive) into a throwaway folder with no .git, so nothing
     made here can be committed or pushed;
  2. reads each sound in spec/release_sounds.json from the synced Google Drive folder and stops
     if a file is missing or its SHA-256 differs;
  3. cuts a stretch (sourceSeconds) or evens out a clip that dies away (levelOut) where the
     manifest asks, makes the stems (mellow-render stem), renders the iOS alarm files (mellow-render) and
     writes the licences into that copy's catalog, then stops if any placeholder is left;
  4. builds what you ask for into an output folder outside the repo.

Usage (from the repository root):
  tools/release/release_build.py sounds            stems and iOS files only, to listen to
  tools/release/release_build.py ios               signed App Store archive (.xcarchive)
  tools/release/release_build.py android           release app bundle (.aab)
  tools/release/release_build.py android-device    debug build with the real sounds, installed on the
                                                   connected Android phone (ANDROID_SERIAL)
  tools/release/release_build.py ios-device        debug build with the real sounds, installed on the
                                                   iPhone MELLOW_IOS_DEVICE (UDID)

Environment:
  MELLOW_SOUNDS_DIR   the folder with the source files (default: the synced Google Drive
                      folder named in spec/release_sounds.json)
  MELLOW_RELEASE_OUT  where results go (default: ~/MellowClockReleases/<commit>)
  DEVELOPMENT_TEAM    Apple team ID, for ios
  MELLOW_UPLOAD_KEYSTORE  Play upload keystore, for android (default ~/MellowClockKeys/mellowclock-upload.jks;
                          if there is none, the bundle is unsigned). The script asks for the passwords
                          unless MELLOW_UPLOAD_KEYSTORE_PASSWORD / MELLOW_UPLOAD_KEY_PASSWORD are set.
  MELLOW_UPLOAD_KEY_ALIAS key alias (default: upload)
"""
import getpass, glob, hashlib, json, os, pathlib, shutil, subprocess, sys, tempfile, wave

ROOT = pathlib.Path(__file__).resolve().parents[2]


def die(msg):
    sys.exit(f"release_build: {msg}")


def run(cmd, cwd, env=None):
    print("+", " ".join(str(c) for c in cmd), flush=True)
    subprocess.run([str(c) for c in cmd], cwd=cwd, check=True, env=env)


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def level_out(source, dest, max_boost_db=30.0):
    """Decodes `source` to 16-bit WAV (afconvert) and evens out its level: a clip that dies away
    (a struck bell, a piano phrase) is raised bit by bit to the level of its loudest second, so the
    alarm's own fade is what the listener hears. Short swells and strikes stay as they are, because
    the level is measured over about a second. The tail that is more than `max_boost_db` below the
    loudest second is dropped instead of raised, so background noise isn't boosted."""
    import array, math
    full = dest.with_name(dest.stem + "_full.wav")
    subprocess.run(["afconvert", "-f", "WAVE", "-d", "LEI16", str(source), str(full)], check=True)
    with wave.open(str(full)) as w:
        params, rate, ch = w.getparams(), w.getframerate(), w.getnchannels()
        data = array.array("h", w.readframes(w.getnframes()))
    win = rate // 4  # 250 ms steps
    frames = len(data) // ch
    steps = frames // win
    if steps < 4:
        die(f"{source.name}: too short to level out")
    ms = [sum(v * v for v in data[i * win * ch:(i + 1) * win * ch]) / (win * ch) for i in range(steps)]
    # Level over about a second (five steps), centred on each step.
    env = [math.sqrt(sum(ms[max(0, i - 2):i + 3]) / len(ms[max(0, i - 2):i + 3])) + 1e-9 for i in range(steps)]
    ref = max(env)
    floor = ref * 10 ** (-max_boost_db / 20)
    keep = max(i for i, e in enumerate(env) if e >= floor) + 1  # steps to keep
    gains = [ref / e for e in env[:keep]]
    out = array.array("h")
    peak = 0.0
    scaled = []
    for f in range(keep * win):
        # gain moves smoothly from one step's centre to the next
        pos = f / win - 0.5
        i = min(max(int(math.floor(pos)), 0), keep - 1)
        j = min(i + 1, keep - 1)
        t = min(max(pos - i, 0.0), 1.0)
        g = gains[i] * (1 - t) + gains[j] * t
        for c in range(ch):
            v = data[f * ch + c] * g
            scaled.append(v)
            peak = max(peak, abs(v))
    k = min(1.0, 32000 / peak) if peak else 1.0  # no clipping; the stem step sets the loudness later
    out.extend(int(round(v * k)) for v in scaled)
    with wave.open(str(dest), "wb") as o:
        o.setparams(params)
        o.writeframes(out.tobytes())
    return dest


def cut(source, start, end, dest):
    """Decodes `source` to 16-bit WAV (afconvert) and keeps only start..end seconds."""
    full = dest.with_name(dest.stem + "_full.wav")
    subprocess.run(["afconvert", "-f", "WAVE", "-d", "LEI16", str(source), str(full)], check=True)
    with wave.open(str(full)) as w:
        params, rate = w.getparams(), w.getframerate()
        if not 0 <= start < end <= w.getnframes() / rate:
            die(f"{source.name}: sourceSeconds {start}-{end} is outside the file")
        w.setpos(int(start * rate))
        frames = w.readframes(int((end - start) * rate))
    with wave.open(str(dest), "wb") as o:
        o.setparams(params)
        o.writeframes(frames)
    return dest


def sounds_dir(manifest):
    if os.environ.get("MELLOW_SOUNDS_DIR"):
        return pathlib.Path(os.environ["MELLOW_SOUNDS_DIR"])
    found = glob.glob(str(pathlib.Path.home() / "Library/CloudStorage/GoogleDrive-*" / manifest["sourceFolder"]))
    if len(found) != 1:
        die(f"can't find the synced Drive folder {manifest['sourceFolder']!r}; set MELLOW_SOUNDS_DIR")
    return pathlib.Path(found[0])


def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else ""
    if mode not in ("sounds", "ios", "android", "android-device", "ios-device"):
        die("usage: release_build.py sounds|ios|android|android-device|ios-device")
    test_only = mode in ("sounds", "android-device", "ios-device")
    # The private sounds never go near CI.
    if os.environ.get("CI") or os.environ.get("GITHUB_ACTIONS"):
        die("refusing to run in CI: the real sounds are private and only built on the owner's Mac")

    dirty = subprocess.run(["git", "status", "--porcelain"], cwd=ROOT, capture_output=True, text=True, check=True).stdout
    if dirty and not test_only:
        die("commit or stash your changes first, so the build matches a commit")
    commit = subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=ROOT, capture_output=True, text=True, check=True).stdout.strip()

    manifest = json.loads((ROOT / "spec/release_sounds.json").read_text())
    src = sounds_dir(manifest)
    for s in manifest["sounds"]:
        f = src / s["sourceFile"]
        if not f.is_file():
            die(f"{s['id']}: missing {f}")
        if sha256(f) != s["sourceSha256"]:
            die(f"{s['id']}: {f.name} has changed since it was chosen (SHA-256 differs); update spec/release_sounds.json on purpose")

    out = pathlib.Path(os.environ.get("MELLOW_RELEASE_OUT", pathlib.Path.home() / "MellowClockReleases" / commit))
    if ROOT in out.resolve().parents or out.resolve() == ROOT:
        die("the output folder must be outside the repository")
    out.mkdir(parents=True, exist_ok=True)

    # 1. A plain copy of the commit, with no .git.
    work = pathlib.Path(tempfile.mkdtemp(prefix="mellowclock-release-")) / "mellowclock"
    work.mkdir()
    if dirty:  # test modes only: include uncommitted work, so you can try it before committing
        files = subprocess.run(["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"], cwd=ROOT,
                               capture_output=True, check=True).stdout
        files = b"\0".join(f for f in files.split(b"\0") if f and (ROOT / f.decode()).exists())
        archive = subprocess.run(["tar", "-c", "--null", "-T", "-"], cwd=ROOT, input=files, capture_output=True, check=True).stdout
    else:
        archive = subprocess.run(["git", "archive", "HEAD"], cwd=ROOT, capture_output=True, check=True).stdout
    subprocess.run(["tar", "-x", "-C", work], input=archive, check=True)
    print(f"working copy: {work}")

    # 2-3. Real stems, iOS files and catalog in the copy only.
    run(["swift", "build", "-c", "release", "--package-path", work / "tools/renderer"], cwd=work)
    render = work / "tools/renderer/.build/release/mellow-render"
    catalog_path = work / "spec/sound_catalog.json"
    catalog = json.loads(catalog_path.read_text())
    by_id = {e["id"]: e for e in catalog}
    for s in manifest["sounds"]:
        e = by_id.get(s["id"]) or die(f"{s['id']} is not in the catalog")
        stem_in = src / s["sourceFile"]
        if "sourceSeconds" in s:  # use only this stretch; the stem step loops it to fill the clip
            stem_in = cut(stem_in, *s["sourceSeconds"], work.parent / f"{s['id']}_cut.wav")
        if s.get("levelOut"):  # raise a clip that dies away, so the fade isn't cancelled
            stem_in = level_out(stem_in, work.parent / f"{s['id']}_level.wav")
        # The fade is built into each source (the apps no longer fade), so keep its quiet start.
        fade = ["--add-fade-from-db", str(s["addFadeFromDb"])] if "addFadeFromDb" in s else []
        run([render, "stem", "--in", stem_in, "--out", work / "spec" / e["stemFile"], "--built-in-fade", *fade], cwd=work)
        e["stemSha256"] = sha256(work / "spec" / e["stemFile"])
        e["licence"], e["source"] = s["licence"], s["source"]
    catalog_path.write_text(json.dumps(catalog, indent=2) + "\n")
    run([render, "--require-all"], cwd=work)  # renders the iOS files and writes iosSha256
    run([render, "--check", "--require-all"], cwd=work)
    left = [e["id"] for e in json.loads(catalog_path.read_text()) if "PLACEHOLDER" in e["licence"] + e["source"]]
    if left:
        die(f"placeholder sounds left: {', '.join(left)}")

    if mode == "sounds":
        dest = out / "sounds"
        dest.mkdir(exist_ok=True)
        for e in catalog:
            shutil.copy(work / "spec" / e["stemFile"], dest / f"{e['id']}_stem_android.wav")
            shutil.copy(work / "ios/MellowClock/Resources/Sounds" / e["iosFile"], dest / f"{e['id']}_ios_with_fade.wav")
        print(f"\nSounds to listen to: {dest}")
    elif mode == "android-device":
        env = dict(os.environ)
        env.setdefault("ANDROID_HOME", str(pathlib.Path.home() / "Library/Android/sdk"))
        if not env.get("ANDROID_SERIAL"):
            die("set ANDROID_SERIAL to the phone's serial (adb devices), so the build can't go to the wrong device")
        run(["./gradlew", "installDebug"], cwd=work / "android", env=env)
        print(f"\nInstalled on {env['ANDROID_SERIAL']} (debug build, real sounds)")
    elif mode == "ios-device":
        team = os.environ.get("DEVELOPMENT_TEAM") or die("set DEVELOPMENT_TEAM to your Apple team ID")
        device = os.environ.get("MELLOW_IOS_DEVICE") or die("set MELLOW_IOS_DEVICE to the iPhone's UDID (xcrun devicectl list devices)")
        dd = work.parent / "dd"
        run(["xcodebuild", "build", "-project", "ios/MellowClock.xcodeproj", "-scheme", "MellowClock", "-configuration", "Debug",
             "-destination", f"id={device}", "-derivedDataPath", dd, f"DEVELOPMENT_TEAM={team}", "-allowProvisioningUpdates", "-quiet"], cwd=work)
        run(["xcrun", "devicectl", "device", "install", "app", "--device", device,
             dd / "Build/Products/Debug-iphoneos/MellowClock.app"], cwd=work)
        print(f"\nInstalled on {device} (debug build, real sounds)")
    elif mode == "ios":
        team = os.environ.get("DEVELOPMENT_TEAM") or die("set DEVELOPMENT_TEAM to your Apple team ID")
        archive_path = out / "MellowClock.xcarchive"
        run(["xcodebuild", "archive", "-project", "ios/MellowClock.xcodeproj", "-scheme", "MellowClock",
             "-configuration", "Release", "-destination", "generic/platform=iOS", "-archivePath", archive_path,
             f"DEVELOPMENT_TEAM={team}", "-allowProvisioningUpdates"], cwd=work)
        print(f"\nArchive: {archive_path}\nUpload it from Xcode > Window > Organizer.")
    else:
        env = dict(os.environ)
        env.setdefault("ANDROID_HOME", str(pathlib.Path.home() / "Library/Android/sdk"))
        cmd = ["./gradlew", "bundleRelease"]
        default_store = pathlib.Path.home() / "MellowClockKeys/mellowclock-upload.jks"
        store = os.environ.get("MELLOW_UPLOAD_KEYSTORE") or (str(default_store) if default_store.is_file() else "")
        signed = bool(store)
        if signed:
            if not pathlib.Path(store).expanduser().is_file():
                die(f"keystore not found: {store}")
            store_pw = os.environ.get("MELLOW_UPLOAD_KEYSTORE_PASSWORD") or getpass.getpass(f"Password for {store}: ")
            key_pw = os.environ.get("MELLOW_UPLOAD_KEY_PASSWORD") or \
                getpass.getpass("Key password (press Enter if it's the same): ") or store_pw
            # Android Gradle's injected signing properties, passed through the environment
            # (ORG_GRADLE_PROJECT_*) so the passwords never appear in the command line or an error.
            p = "ORG_GRADLE_PROJECT_android.injected.signing."
            env[p + "store.file"] = str(pathlib.Path(store).expanduser())
            env[p + "store.password"] = store_pw
            env[p + "key.alias"] = os.environ.get("MELLOW_UPLOAD_KEY_ALIAS", "upload")
            env[p + "key.password"] = key_pw
        print("+ ./gradlew bundleRelease" + (f" (signed with {store})" if signed else ""), flush=True)
        if subprocess.run(cmd, cwd=work / "android", env=env).returncode != 0:
            die("gradle bundleRelease failed (see above); a wrong password shows as 'keystore password was incorrect'")
        aab = out / "mellowclock-release.aab"
        shutil.copy(work / "android/app/build/outputs/bundle/release/app-release.aab", aab)
        print(f"\nApp bundle: {aab}" + ("" if signed else "\nNot signed: no upload keystore found (set MELLOW_UPLOAD_KEYSTORE)."))

    shutil.rmtree(work.parent, ignore_errors=True)


if __name__ == "__main__":
    main()
