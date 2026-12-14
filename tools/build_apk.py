# -*- coding: utf-8 -*-
"""Build a signed APK without Gradle, using the SDK build-tools directly.

Pipeline: aapt2 compile -> aapt2 link -> javac -> d8 -> zip(dex + xposed meta)
          -> zipalign -> apksigner.

Every tool is invoked with its *relative* path from the project root: AOSP's native
Windows tools (aapt2) cannot open absolute paths that contain non-ASCII characters,
while a relative path resolves through the process working directory and works fine.
"""
import os
import shutil
import subprocess
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Relative-to-ROOT paths: safe to hand to native Windows tools.
AAPT2 = "tools/android-sdk/build-tools/37.0.0/aapt2.exe"
ZIPALIGN = "tools/android-sdk/build-tools/37.0.0/zipalign.exe"
APKSIGNER_JAR = "tools/android-sdk/build-tools/37.0.0/lib/apksigner.jar"
D8_JAR = "tools/android-sdk/build-tools/37.0.0/lib/d8.jar"
JAVA = "tools/jdk/bin/java.exe"
JAVAC = "tools/jdk/bin/javac.exe"
KEYTOOL = "tools/jdk/bin/keytool.exe"

ANDROID_JAR = "tools/android-sdk/platforms/android-37.2/android.jar"
LIBXPOSED_JAR = "tools/downloads/libxposed-api-102.0.0.jar"
AAR = "tools/downloads/api-102.0.0.aar"
KEYSTORE = "tools/debug.keystore"

MANIFEST = "app/src/main/AndroidManifest.xml"
JAVA_SRC = "app/src/main/java"
RES = "app/src/main/res"
RESOURCES = "app/src/main/resources"

BUILD = "build"
OUT = "dist"

PKG = "io.github.pangy94.hypervolume"
VERSION_NAME = "3.3.0"
VERSION_CODE = "77"
MIN_SDK = "31"
TARGET_SDK = "37"
OUT_NAME = f"HyperVolume-{VERSION_NAME}.apk"


def run(cmd, **kwargs):
    def display(c):
        if c.startswith("pass:"):
            return "pass:***"
        return f'"{c}"' if " " in c else c

    printable = " ".join(display(c) for c in cmd)
    print(f"$ {printable}", flush=True)
    proc = subprocess.run(cmd, capture_output=True, text=True,
                          encoding="utf-8", errors="replace", cwd=ROOT, **kwargs)
    if proc.returncode != 0:
        if proc.stdout and proc.stdout.strip():
            print(proc.stdout.strip(), file=sys.stderr, flush=True)
        if proc.stderr and proc.stderr.strip():
            print(proc.stderr.strip(), file=sys.stderr, flush=True)
        raise SystemExit(f"command failed ({proc.returncode}): {printable}")
    return proc


def abs_of(rel):
    return os.path.join(ROOT, *rel.split("/"))


def java_sources():
    out = []
    for base, _dirs, files in os.walk(abs_of(JAVA_SRC)):
        for f in files:
            if f.endswith(".java"):
                rel = os.path.relpath(os.path.join(base, f), ROOT)
                out.append(rel.replace(os.sep, "/"))
    return sorted(out)


def ensure_dirs():
    shutil.rmtree(abs_of(BUILD), ignore_errors=True)
    os.makedirs(abs_of(BUILD), exist_ok=True)
    os.makedirs(abs_of(OUT), exist_ok=True)


def ensure_libxposed():
    jar = abs_of(LIBXPOSED_JAR)
    if os.path.exists(jar):
        return
    with zipfile.ZipFile(abs_of(AAR)) as z, z.open("classes.jar") as src, open(jar, "wb") as dst:
        shutil.copyfileobj(src, dst)
    print("extracted classes.jar from libxposed aar")


def build_manifest():
    with open(abs_of(MANIFEST), encoding="utf-8") as fh:
        text = fh.read()
    if "package=" not in text:
        text = text.replace("<manifest ", f'<manifest package="{PKG}" ', 1)
    rel = f"{BUILD}/AndroidManifest.xml"
    with open(abs_of(rel), "w", encoding="utf-8") as fh:
        fh.write(text)
    return rel


def build_resources(manifest):
    compiled = f"{BUILD}/res.zip"
    run([AAPT2, "compile", "--dir", RES, "-o", compiled])
    gen = f"{BUILD}/gen"
    apk = f"{BUILD}/resources.apk"
    run([
        AAPT2, "link",
        "-o", apk,
        "-I", ANDROID_JAR,
        "--manifest", manifest,
        "-R", compiled,
        "--java", gen,
        "--min-sdk-version", MIN_SDK,
        "--target-sdk-version", TARGET_SDK,
        "--version-code", VERSION_CODE,
        "--version-name", VERSION_NAME,
        "--auto-add-overlay",
    ])
    return apk, gen


def compile_java(gen):
    classes = f"{BUILD}/classes"
    os.makedirs(abs_of(classes), exist_ok=True)
    r_java = f"{gen}/{PKG.replace('.', '/')}/R.java"
    sources = java_sources() + [r_java]
    run([
        JAVAC,
        "-encoding", "UTF-8",
        "-source", "17", "-target", "17",
        "-nowarn", "-Xlint:-options",
        "-classpath", f"{ANDROID_JAR};{LIBXPOSED_JAR}",
        "-d", classes,
    ] + sources)
    return classes


def dex(classes):
    dex_dir = f"{BUILD}/dex"
    os.makedirs(abs_of(dex_dir), exist_ok=True)
    classes_jar = f"{BUILD}/classes.jar"
    run(["tools/jdk/bin/jar.exe", "cf", classes_jar, "-C", classes, "."])
    run([
        JAVA, "-cp", D8_JAR,
        "com.android.tools.r8.D8",
        "--release",
        "--min-api", MIN_SDK,
        "--lib", ANDROID_JAR,
        "--output", dex_dir,
        classes_jar,
    ])
    return f"{dex_dir}/classes.dex"


def package_apk(resources_apk, classes_dex):
    merged = f"{BUILD}/merged.apk"
    with zipfile.ZipFile(abs_of(resources_apk)) as src, \
            zipfile.ZipFile(abs_of(merged), "w", zipfile.ZIP_DEFLATED) as dst:
        for item in src.infolist():
            dst.writestr(item, src.read(item.filename))
        dst.write(abs_of(classes_dex), "classes.dex")
        meta = abs_of(RESOURCES) + os.sep + os.path.join("META-INF", "xposed")
        if os.path.isdir(meta):
            for name in sorted(os.listdir(meta)):
                dst.write(os.path.join(meta, name), f"META-INF/xposed/{name}")
    return merged


def load_signing():
    props_path = abs_of("keystore.properties")
    if os.path.exists(props_path):
        props = {}
        for line in open(props_path, encoding="utf-8"):
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            props[k.strip()] = v.strip()
        store = abs_of(props.get("storeFile", "") or "keystore/hypervolume-release.jks")
        if os.path.exists(store):
            print("signing: release keystore", os.path.basename(store))
            return (store, props.get("storePassword", ""),
                    props.get("keyAlias", "hypervolume"),
                    props.get("keyPassword", ""))
    print("signing: debug keystore (no keystore.properties)")
    return (KEYSTORE, "android", "androiddebugkey", "android")


def sign_and_align(merged):
    store, store_pass, alias, key_pass = load_signing()
    if not os.path.exists(abs_of(KEYSTORE)) and store == KEYSTORE:
        run([
            KEYTOOL, "-genkeypair",
            "-keystore", KEYSTORE,
            "-storepass", "android",
            "-keypass", "android",
            "-alias", "androiddebugkey",
            "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
            "-dname", "CN=MultiVolume Adaptive, OU=DSH, O=DSH, L=Beijing, C=CN",
        ])
    aligned = f"{BUILD}/aligned.apk"
    run([ZIPALIGN, "-f", "-p", "4", merged, aligned])
    final = f"{OUT}/{OUT_NAME}"
    run([
        JAVA, "-jar", APKSIGNER_JAR, "sign",
        "--ks", store,
        "--ks-pass", "pass:" + store_pass,
        "--key-pass", "pass:" + key_pass,
        "--ks-key-alias", alias,
        "--out", final,
        aligned,
    ])
    run([JAVA, "-jar", APKSIGNER_JAR, "verify", "--print-certs", final])
    return final


def main():
    ensure_dirs()
    ensure_libxposed()
    manifest = build_manifest()
    resources_apk, gen = build_resources(manifest)
    classes = compile_java(gen)
    classes_dex = dex(classes)
    merged = package_apk(resources_apk, classes_dex)
    final = sign_and_align(merged)

    print("\n=== APK ===")
    print(final, os.path.getsize(abs_of(final)), "bytes")
    run([AAPT2, "dump", "badging", final])
    run([JAVA, "-jar", APKSIGNER_JAR, "verify", "--print-certs", final])
    print("BUILD_OK", flush=True)


if __name__ == "__main__":
    main()
