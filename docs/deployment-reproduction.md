# EATXT deployment on a clean machine — reproduction report

**Date:** 2026-12-18  
**Repository state tested (baseline):** commit `c79da41` ("add more information")  
**Question:** An independent reviewer could not launch EATXT via *Run As → Eclipse Application*,
while the two authors could. Is this a code/configuration problem or an operating problem?

**Short answer:** It is a repository/configuration problem. Following `README.md` /
`User_Manual.pdf` step by step on a clean machine fails **every time**, even with the exact
Eclipse version and Java version the manual recommends. The authors could run it only because
their own workspaces contained state that is not in Git.

---

## 1. Clean environment

Everything was set up in an isolated folder (`C:\eatxt-clean`). The authors' Eclipse
installation, `~/.p2` cache and workspaces were not used.

| Item | Detail |
|---|---|
| OS / CPU | Windows 11 x64 |
| Eclipse installs | Fresh unzips of *Eclipse Modeling Tools* **2023-06** (JDT 3.34, PDE 3.17, bundled JustJ JRE 17.0.7) and **2025-06** (JDT 3.42, PDE 3.20, bundled JustJ JRE 21) |
| Xtext | Installed from the matching release-train site, as a user would via Marketplace / Install New Software: Xtext 2.31 (2023-06) and 2.39 (2025-06) |
| Isolation | `-Duser.home=C:/eatxt-clean/home/<version>` in each `eclipse.ini`, so there was no shared p2 pool or Oomph state. Each scenario used a brand-new workspace and its own **fresh `git clone`** |
| Extra JDK | Temurin JDK 11.0.33, used only in scenario S3 |

The GUI steps (import, *Set as Active Target Platform*, running the MWE2 workflow, launching the
runtime Eclipse, opening `example.eatxt`) were done in the real Eclipse UI. Files and folders
were handed to Eclipse through its launcher (`eclipse.exe <folder>`, `--launcher.openFile`).
That opens the same *Import Projects* wizard and editors a user would get.

### Scenarios

| ID | Eclipse | Workspace default JRE | Represents |
|---|---|---|---|
| S1 | 2023-06 | bundled Java 17 | The newest Eclipse the manual lists as tested, with the Java level the manual asks for in step 4a |
| S2 | 2025-06 | bundled Java 21 | A reviewer who downloads the current Eclipse |
| S3 | 2023-06 | JDK 11 | A reviewer who follows the prerequisite "Java version no less than 11" |

---

## 2. Results (baseline, before any change)

| Step (manual) | S1 2023-06 / Java 17 | S2 2025-06 / Java 21 | S3 2023-06 / JDK 11 |
|---|---|---|---|
| 2. Import projects | OK (11 projects) | OK | OK |
| 3. Set as Active Target Platform | **OK**: all 5 update sites still resolve (old Orbit *drops* URLs redirect to *drops2*) | OK | OK |
| Errors left after step 3 | 13 (as the manual says) | **21** | **14** |
| 4. Run `GenerateEatxt.mwe2` | **FAILS** | FAILS (see below) | FAILS |
| Run As → Eclipse Application | Runtime starts, but the **EATXT editor cannot open** | — | — |

### S1: the documented, tested setup fails

1. After the target platform is active, 13 errors remain. Ten of them come from the generated
   code that is not in Git: three *"Project … is missing required source folder: 'src-gen'"*
   (`org.bumble.eatxt`, `.ide`, `.ui`) and seven MANIFEST errors about exported packages that
   would only exist in the generated code. The other three are
   ***"The project cannot be built until build path errors are resolved"***.
   ![S1 problems](reproduction/s1-2306-after-target-problems.jpg)
2. Because of that build path error, JDT does **not compile `org.bumble.eatxt` at all**:
   `bin/` holds 0 class files. That includes `EatxtMWE2MetaModelRegistrar.java`, which the MWE2
   workflow needs.
3. Running the workflow (with *Proceed* in the "Errors exist" dialog, as the manual says)
   fails with
   `XtextLinkingDiagnostic: null:11 Couldn't resolve reference to JvmType 'EatxtMWE2MetaModelRegistrar'`.
   ![S1 MWE2 failure](reproduction/s1-2306-mwe2-failure.jpg)
   This is exactly *Common Problem 2* in the manual. The manual blames the Java version, but
   here it happens on Java 17. The real cause is the chicken-and-egg problem in steps 1–2.
4. So `src-gen` is never created. *Run As → Eclipse Application* still starts a runtime
   Eclipse after another *Proceed* dialog. But opening `example.eatxt` shows
   ***"Plug-in org.bumble.eatxt.ui was unable to load class org.bumble.eatxt.ui.EatxtExecutableExtensionFactory"***
   (`ClassNotFoundException`). The editor does not work.
   ![S1 runtime failure](reproduction/s1-2306-runtime-editor-failure.jpg)

**Why it works for the authors:** their working copies already contain `src-gen/` and
`xtend-gen/` from earlier generator runs. Git ignores these folders (`**/src-gen`,
`**/xtend-gen`), so they never reach a fresh clone. Once the folders exist, even empty,
JDT compiles the registrar and MWE2 can run.

### S2: newer Eclipse adds a hard compiler error

On top of everything in S1, Eclipse 2025-06 refuses to compile the old EAST-ADL plugins:

* `Compiling for Java version '1.5' is no longer supported` (`org.artop.eel.common`)
* `Compiling for Java version '1.6' is no longer supported` (`org.eclipse.eatop.common`, `org.eclipse.eatop.geastadl.edit`)

These are set by their `.settings/org.eclipse.jdt.core.prefs` (compliance 1.5/1.6). The errors
cascade: `org.eclipse.eatop.common` produces no classes, so `org.bumble.eatxt.common` cannot resolve
`EastADLURIFactory`, and so on.
![S2 problems](reproduction/s2-2506-after-target-problems.jpg)

### S3: the "Java ≥ 11" prerequisite is wrong

With JDK 11 as the workspace JRE (allowed by *Prerequisites 1*), `org.bumble.eatxt` also reports
***"The project was not built due to 'release 17 is not found in the system'"***. That project is
compiled with `compliance=17` and `release=enabled`, while its MANIFEST still says
`Bundle-RequiredExecutionEnvironment: JavaSE-11`, and the saved launch configuration
`Launch Runtime Eclipse.launch` asks for a `JavaSE-11` JRE.
![S3 problems](reproduction/s3-2306-jdk11-after-target-problems.jpg)

---

## 3. Root causes (ranked by impact)

| # | Cause | Effect | Evidence |
|---|---|---|---|
| R1 | Generated folders `src-gen/`, `xtend-gen/` are git-ignored, and the `.classpath` files require them | On a fresh clone nothing in `org.bumble.eatxt` compiles, so MWE2 cannot start, so the editor never gets generated. **This alone blocks every user except those with an older working copy.** | S1 |
| R2 | Inconsistent Java levels: compliance 1.5/1.6/1.8/17 across plugins, BREE `JavaSE-11` on a project compiled for 17, launch config pinned to `JavaSE-11`, `.classpath` using whatever the workspace default JRE is | Fails on JDK 11 (S3). Fails on any current Eclipse (S2), since JDT no longer compiles for Java below 1.8 | S2, S3 |
| R3 | The documentation contradicts itself: Java ≥ 11 vs ≥ 17. It says "set the target platform" but also "install Sphinx 0.13.1 / LSP4J 0.24 into your IDE". It misdiagnoses Problem 2. It points to another repository that needs an invitation. It names no exact Eclipse version | A careful reviewer can follow the text and still fail, and the troubleshooting section sends them the wrong way | Manual review |
| R4 | The saved launch configuration has bundle validation turned off (`automaticValidate=false`) | Missing or broken bundles are not reported before launch. The user sees a runtime Eclipse that looks fine but has no working editor | S1 |
| R5 | The 2021-03 target platform has no SWT for macOS on Apple Silicon (`org.eclipse.swt.cocoa.macosx.aarch64` returns 404 on the 4.19 update site; x86_64 is present) | A reviewer on an M1/M2/M3 Mac with a native Eclipse cannot start the runtime Eclipse at all | Checked on the update site; not run (no Mac available) |
| R6 | `org.bumble.eatxt.target.target` is out of sync with its source `.tpd` (`org.eclipse.sphinx.runtime.feature.group` is only in the `.tpd`) | No effect on a clean run (the `.target` resolves fine), but it confuses maintainers | Diff |

Not a cause: all target-platform update sites still resolve (checked 2026-12-18).
Sphinx 0.11.2 artifacts log "md5 digest" security warnings during resolution, but these are
warnings only.

---

## 4. Phase 1 fixes and verification

### 4.1 Changes (Phase 1)

| Cause | Fix |
|---|---|
| R1 | `src-gen/` and `xtend-gen/` now exist in a fresh clone: each holds an empty `.gitkeep`, and `eatxt/.gitignore` ignores the folders' *contents* (`**/src-gen/*`, `!**/src-gen/.gitkeep`). `GenerateEatxt.mwe2` tells the Xtext cleaner to keep `.gitkeep` (`cleaner = { exclude = ".gitkeep" }`). |
| R2 | All 9 plug-ins: compiler compliance, source and target `17` with `--release`; `Bundle-RequiredExecutionEnvironment: JavaSE-17`. Each `.classpath` is bound to the `JavaSE-17` execution environment, not the workspace default JRE. The launch configuration uses `JavaSE-17`. |
| R3 | `README.md` rewritten as the single supported path, with exact versions and a troubleshooting table. It states that `User_Manual.pdf` is superseded. |
| R4 | `Launch Runtime Eclipse.launch`: `automaticValidate=true`. |
| R5 | Documented in the README (on Apple Silicon, use the x86_64 Eclipse under Rosetta). Not fixed in code: that would mean moving the target platform to Eclipse 2021-06 or newer. |
| R6 | `.tpd` re-synced with the `.target`; `http://` changed to `https://`. |

### 4.2 Re-test in new clean environments

Same machine and Eclipse installations as in section 1, but new workspaces (`ws/v1-2306`,
`ws/v2-2506`, `ws/v3-2306-jdk11`) and new source copies containing exactly the files a clone of the
fixed repository contains (`git ls-files -co --exclude-standard`). Each run followed the README
literally (steps 3 to 7).

| Scenario | After target platform | MWE2 workflow | Problems after MWE2 | Runtime: `example.eatxt` in EATXT editor | Result |
|---|---|---|---|---|---|
| V1 = S1: Eclipse 2023-06, Java 17 | 30 errors, all "generated type/package missing"; `org.bumble.eatxt` **compiles** (`EatxtMWE2MetaModelRegistrar.class` present) | **`Done.`** | **0 errors** | **Opens**: highlighting, outline, cross-references resolved | **Pass** (before: fail) |
| V2 = S2: Eclipse 2025-06 | Same 30; legacy plug-ins now compile (eatop.common 32 classes, before 0) | **`Done.`** | **0 errors** | **Opens** | **Pass** (before: fail) |
| V3 = S3: Eclipse 2023-06, JDK 11 as only/default JRE | 9 × `Unbound classpath container: 'JRE System Library [JavaSE-17]'`: a clear, actionable message where before the build failed silently with "release 17 is not found" | — | — | — | **Fails as designed** |
| V3, after adding a Java 17 runtime to *Installed JREs* (JDK 11 stays default) | 30, as V1 | **`Done.`** (ran on Java 17, chosen by the execution environment) | **0 errors** | (not repeated: same build as V1) | **Pass** |

Further checks:

* `.gitkeep` files survive the MWE2 run (the cleaner exclusion works), so a regenerated tree
  can still be committed without losing the bootstrap.
* `automaticValidate=true` produced no validation dialog: the bundle set is consistent.
* In V2, Eclipse 2025-06 picked the system JDK 17 (`C:\Program Files\Java\jdk-17`) for MWE2 and the
  runtime, because it matches `JavaSE-17`. Any Java 17+ works.
* A **brand-new** runtime workspace shows a one-time, harmless dialog: "Could not find a valid
  configuration for Intro Part". The 2021-03 target has no product intro. Click *OK*.
* A transient p2 "Problems loading repositories" on one Eclipse restart (V3) went away with
  *Reload Target Platform*.

![V1 MWE2 success](reproduction/v1-2306-mwe2-success.jpg)
![V1 runtime editor](reproduction/v1-2306-runtime-editor-works.jpg)
![V2 runtime editor](reproduction/v2-2506-runtime-editor-works.jpg)
![V3 before a Java 17 runtime is registered](reproduction/v3-2306-jdk11-unbound-javase17.jpg)

### 4.3 New finding: R7, the EAXML (de)serialisation plug-in is missing (resolved, see section 5)

Once the editor could start, the re-test went further than the baseline ever did, and it found a
defect that the configuration fixes cannot address:

* Importing `org.bumble.eatxt.examples` (which contains `example.eaxml`) raises "*'Building' has
  encountered a problem*". The Xtext builder fails with
  `NoClassDefFoundError: org/eclipse/eatop/serialization/SerializationFactory`, thrown from
  `Eastadl22ResourceImpl.createXMLLoad` (`lib/eastadl22.jar`). The call comes from
  `EatxtScopeProvider.getEMFModel` while loading the `.eaxml`.
* *Convert to EAXML…* fails with the same error and writes no file (V2). *Convert to EAtxt…*
  reads `.eaxml` through the same class, so it is affected too.
* Cause: the class lives in the plug-in `org.eclipse.eatop.serialization`. That plug-in exists in
  the original `blended-modeling/eatxt` repository but never existed in this one. Commit
  `4cb6430` ("Remove the dependency on serialization", 2025-04-15) removed the `Require-Bundle`
  so that the manifest would resolve. The pre-compiled `eastadl22.jar` still calls the class
  (`createXMLLoad`, `createXMLSave`, `createXMLHelper`).
* This also explains "only my colleague and I could run it": a workspace that already contains
  the original repository's projects supplies `org.eclipse.eatop.serialization` without anyone
  noticing.
* Not affected: editing `.eatxt` files (highlighting, validation, outline, references inside
  `.eatxt` files).
* Fix: add `org.eclipse.eatop.serialization` from `blended-modeling/eatxt` (EPL) to
  `eatxt/plugins/`, restore the `Require-Bundle` entry, then re-test conversion in both
  directions. This was done; see section 5.

## 5. Restoring `org.eclipse.eatop.serialization` (R7) and round-trip verification

### 5.1 Changes

* Added `eatxt/plugins/org.eclipse.eatop.serialization`, copied from `blended-modeling/eatxt` at commit
  `b2b6966`. The Java sources, `about.html` (EPL 1.0), `plugin.properties` and `build.properties`
  are byte-identical to the original. The copyright headers (itemis and others, 2014) are unchanged.
  `PROVENANCE.md` in the plug-in records the source and every change.
* Restored `org.eclipse.eatop.serialization;visibility:=reexport` in the `Require-Bundle` of
  `org.eclipse.eatop.eastadl22`, which reverts commit `4cb6430`.
* Java level 1.6 → 17, like the other plug-ins. One extra change was needed. The plug-in uses
  JAXP/SAX/DOM, and through `sphinx.emf` → `org.apache.xerces` it also receives Orbit's `javax.xml`
  bundle, which contains the same packages as the JDK module `java.xml`. JDT therefore failed with
  81 errors (*"The package org.xml.sax is accessible from more than one module: <unnamed>,
  java.xml"*). Adding `Import-Package` did not help. Limiting the plug-in's JRE container to
  `java.base` (`limit-modules`) fixed it. The compiler then uses the same `javax.xml` bundle that
  OSGi wires at runtime.

### 5.2 Verification (V4: Eclipse 2023-06, Java 17, new workspace)

* Build: the workspace has 30 errors before MWE2, as expected (`src-gen` empty). After MWE2 it has
  **0 errors** and 62 warnings.
* Importing a project with `.eaxml` files: **no builder error**. The R7 symptom is gone.
* *Convert to EAXML…* and *Convert to EAtxt…*: **both work**.
* Round-trip: tested on 3 models that conform to the metamodel. The largest has 104 elements and
  155 cross-references. For each model the structure, attribute values, cross-references
  (target and type), UUIDs and the order of elements are **preserved**. After one cycle, both
  formats reach a **byte-identical** fixed point. Method, results and tools are in
  [`roundtrip/README.md`](roundtrip/README.md).

### 5.3 Further findings

* **F1:** *Convert to EAtxt* refuses models that lack a feature the EAST-ADL metamodel declares
  mandatory (e.g. `FunctionFlowPort.type`). The grammar requires these features. Two of the
  upstream example models have such gaps; `roundtrip/check_mandatory.py` lists them.
* **F2 (fixed):** when that happened, the handler left an empty `.eatxt` file behind and showed no
  error. It caught `IOException` only; the error is a `RuntimeException`.
* **F3 (fixed):** a second *Convert to EAXML* from the same open editor wrote an empty `.eaxml`.
  The first export moved the model out of the editor's resource (`addAll` without copying).

F2 and F3 were defects in the existing `org.bumble.eatxt.ui` handlers, independent of the restored
plug-in. Both handlers now export a copy, serialise into memory, write the file only on success, and
report failures in a dialog. The re-test is in [`roundtrip/README.md`](roundtrip/README.md).
F1 is unchanged: it is a property of the grammar.

---

## 6. Phase 3: ready-to-run packages and update site

Goal: users can install and run EATXT with **no development environment and no manual code
generation**.

### 6.1 Changes

* **Headless build** (Maven 3.9 + Tycho 4.0.13, pomless). `cd eatxt; mvn clean verify` builds
  everything. The files are `eatxt/.mvn/extensions.xml`, `eatxt/.mvn/jvm.config`, `eatxt/pom.xml`,
  and `features/` and `releng/org.bumble.eatxt.{generator,p2,product}`.
  * `jvm.config` passes `--add-opens java.base/java.lang=ALL-UNNAMED` to Maven's own JVM.
    `xtend-maven-plugin` 2.25 brings Guice 3.0, which defines classes by reflection, and Java 17
    blocks that without the flag (`InaccessibleObjectException` in `ClassLoader.defineClass`).
  * Maven's Unix launcher adds the flag by itself only under Git Bash on Windows (MNG-8169). The
    first local builds ran there and passed. The first CI run on Linux showed the failure, which
    also hits builds from cmd or PowerShell. `jvm.config` makes the build independent of the
    launcher.
  * The feature, category and product layout follows the upstream build in
    [blended-modeling/eatxt](https://github.com/blended-modeling/eatxt) (commit `b2b6966`).
    That build was adapted to this repository's plug-in set, to Tycho 4 and to the restored
    serialization plug-in.
  * The EATOP/Artop feature is licensed EPL-1.0, like its plug-ins; the EATXT feature is EPL-2.0.
* **Code generation in the build.** `releng/org.bumble.eatxt.generator` compiles the
  workflow's helper classes and runs `GenerateEatxt.mwe2` in a forked JVM (Xtext 2.25 from Maven
  Central, the same version as the target platform). The generated `src-gen` of
  `org.bumble.eatxt`, `.ide` and `.ui` is **identical** to what the MWE2 run in the IDE produces.
  The `.xtend` sources of the plug-ins are compiled by `xtend-maven-plugin`.
* **Outputs:**
  * `releng/org.bumble.eatxt.p2/target/eatxt-update-site-<version>.zip`, a p2 repository with the
    EATXT feature and the Sphinx and Xerces bundles that release trains no longer contain.
  * `releng/org.bumble.eatxt.product/target/products/eatxt-1.0.0-{win32.win32.x86_64.zip,
    linux.gtk.x86_64.tar.gz, macosx.cocoa.x86_64.tar.gz}`, each about 255 MB. Each package
    contains Eclipse Platform 4.19 (2021-03) with Xtext, Sphinx and EMF, the EATXT plug-ins, the
    example project, and a JustJ **Java 17.0.21** runtime. `eatxt.ini` points `-vm` at that
    runtime.
* **CI:** `.github/workflows/build.yml` runs the build on pushes and pull requests. On a `v*` tag
  it publishes the update site and the packages, plus `SHA256SUMS.txt`, as a GitHub release.
  *It has not run yet, because nothing has been pushed.*
* **Defects found by these tests and fixed:**
  * **P1:** `org.eclipse.eatop.serialization` let JAXP choose the SAX parser. In a stock Eclipse
    IDE that returns the JDK-internal `com.sun.org.apache.xerces` parser. Every EAXML load then
    failed with `ClassCastException: ExtendedErrorHandlerWrapper cannot be cast to
    …XMLErrorHandler`, so references from `.eatxt` into `.eaxml` files and *Convert to EAtxt*
    broke. `ExtendedXMLPersistenceMappingLoadImpl.makeParser()` now always creates the
    `org.apache.xerces` parser.
  * **P2:** `org.bumble.eatxt.ui` did not package its `icons/` folder, which logged
    *"The image could not be loaded: …/icons/eatxt_file.png"*.

### 6.2 Verification

Build: `mvn -B -ntp clean verify` with JDK 17.0.x and Maven 3.9.11 on Windows 11: **BUILD
SUCCESS** (3.5 to 4.5 min with a warm Maven/p2 cache). It passes from Git Bash and, since
`jvm.config` was added, also from PowerShell (`mvn.cmd`), which fails without it.

| ID | Environment | Steps | Result |
|---|---|---|---|
| P-W | Windows 11 x64, **no Java on `PATH`, no `JAVA_HOME`** | Unzip, start `eatxt.exe`, new workspace, import the bundled example, open `example.eatxt`, introduce and undo an error, *Convert to EAXML*, *Convert to EAtxt* | **Pass.** The editor, outline and validation work. Both conversions are **byte-identical** to the results of the development setup (`docs/roundtrip`, T1/T2 step 1). The repeated check of the rebuilt package (with P1 and P2 fixed) is also identical, with an empty error log. [Screenshot](packaging/windows-package-editor.jpg) |
| P-L | Ubuntu on WSL 2 with WSLg (x86_64), **no Java installed** | `tar xzf`, start `eatxt/eatxt`, same steps as P-W | **Pass.** Outputs identical to P-W apart from line endings (LF instead of CRLF); `compare_eaxml.py` reports *EQUIVALENT*. GNU tar prints harmless `LIBARCHIVE.creationtime` warnings. |
| P-M | macOS x86_64 / Apple Silicon | — | **Not tested** (no Mac available). It is built the same way as P-W and P-L; it is not signed, so `xattr -cr EATXT.app` is needed. |
| U-1 | Fresh *Eclipse Modeling Tools* 2023-06 (Xtext 2.31, Java 17.0.7) | Install `org.bumble.eatxt.feature` from the update-site zip plus the 2023-06 release site (p2 director) | Install **passes** (about 20 s; adds Sphinx 0.11.2, LSP4J 0.21 and the EATXT/EATOP bundles). Before P1 was fixed, every EAXML load failed (see P1). |
| U-2 | As U-1, with the rebuilt update site | Import the example, open `example.eatxt`, let the builder link it against `example.eaxml` | **Pass.** 0 errors and an empty error log. [Screenshot](packaging/stock-eclipse-2306-update-site.jpg). The conversion commands were not clicked here: the test harness does not allow context-menu clicks in a full IDE. They run through the same loader that linking exercised. |

### 6.3 Remaining limitations

* **Size:** each package is about 255 MB because it contains a complete Eclipse Platform with
  JDT/PDE (needed by Xtext) and a Java runtime.
* **Platform base:** the packages use Eclipse 2021-03, the version of the target platform.
  Apple-Silicon Macs need Rosetta 2. The window title says *Eclipse Platform*, because the
  product reuses the platform's branding.
* **macOS:** the package is not signed or notarized, and is untested.
* Packaged jars still contain empty `.gitkeep` files and Xtend `._trace` files. This is cosmetic.

## 7. Issues found in manual testing of the package

A manual test of the Windows package from section 6 found two functional problems. Both were
reproduced in a freshly unpacked package, then fixed and re-tested. Each fix is its own commit. The
regression tests are described in [`roundtrip/regression/README.md`](roundtrip/regression/README.md).

### 7.1 Issue 1: round trip added `isElementary false;`

*EATXT → EAXML → EATXT* added `isElementary false;` to every `DesignFunctionType`, although the
original file did not set it.

* **Root cause:** the EATOP EAXML writer, in the restored `org.eclipse.eatop.serialization`, wrote
  every unset single-valued attribute. It wrote the default value where the attribute has one
  (`<IS-ELEMENTARY>false`), and an empty `xsi:nil` element otherwise. The EAXML reader then set the
  attribute, and the Xtext serializer correctly printed it. The import side had no fault. Details:
  finding F4 in [`roundtrip/README.md`](roundtrip/README.md#findings).
* **Fix:** `ExtendedXMLPersistenceMappingSaveImpl` skips optional single-valued attributes that are
  not set, as EMF's own writer does. Mandatory attributes, references and containments are written
  as before.
* **Explicit defaults are kept.** Every optional attribute with a non-null default in
  `eastadl22.ecore` is `unsettable` (17 attributes), so the metamodel distinguishes
  `isElementary false;` from an omitted `isElementary` in every such case. Verified:
  `isElementary false;` and `isElementary true;` survive EATXT → EAXML → EATXT, and an omitted
  value stays omitted.
* **Side effect:** the exports no longer contain empty `xsi:nil` elements, for example 28 → 0 for
  `example.eatxt` and 20 → 0 for the T4 model. They also no longer contain default
  `ACTUAL-`/`REQUIRED-BINDING-TIME` values that were not in the source (T4: 3 → 0).

### 7.2 Issue 2: *New → EAtxt File* created nothing and showed no error

The wizard finished, but no file appeared, and nothing was reported.

* **Root cause 1 (file encoding):** `EatxtFileTemplateProvider.xtend` was stored in ISO-8859-1.
  Its template uses the guillemets `«…»` of Xtend. The Maven build (`project.build.sourceEncoding`
  UTF-8) read it as UTF-8, and so does any Eclipse workspace that uses UTF-8, which is the default of
  newer Eclipse releases. The guillemets therefore became invalid characters. The generated Java
  then used the literal path `"�folder�/�name�.eatxt"` instead of the folder and name the user
  entered. Xtext's `WorkspaceFileGenerator` treats the first segment of that path as a project. That
  project does not exist, so the file could not be created. The same fault is in IDE builds made
  with Eclipse 2023-06 and 2025-06, not only in the package.
* **Root cause 2 (lost error):** Xtext's `TemplateNewFileWizard` catches the exception and only
  logs it through log4j. The package lacked the fragment `org.eclipse.xtext.logging`, which routes
  log4j to the Eclipse log. Eclipse IDE packages contain it. Without it, log4j printed
  `log4j:WARN No appenders could be found` and discarded the message, so `.metadata/.log` was not
  even created.
* **Fixes:**
  * All six Latin-1 sources of `org.bumble.eatxt`, `.ui` and `.ide` were converted to UTF-8. Only
    the template contained non-ASCII code; the others have `ö` or `«` in comments.
  * `.ui`, `.ide` and `.common` got `.settings/org.eclipse.core.resources.prefs` with
    `encoding/<project>=UTF-8`, as `org.bumble.eatxt` already had. Eclipse then reads them as UTF-8
    whatever the workspace default is.
  * The ISO-8859-1 override in `releng/org.bumble.eatxt.generator/pom.xml` is no longer needed and
    was removed.
  * The product (`eatxt.product`, now `type="mixed"`) includes `org.eclipse.xtext.logging`.
* **Verification:**
  * The generated `EmptyEatxtFile.java` now builds the path from `getFolder()` and `getName()`, and
    the content from `"EAPackage " + packageName`.
  * The Maven build reports no encoding warnings.
  * In the rebuilt package, the wizard created `wizardtest.eatxt` in the selected project, with
    `EAPackage WizardPackage`, and opened it.

### 7.3 Regression results (rebuilt Windows package)

| Test | Before the fixes | After |
|---|---|---|
| `run-regression.ps1` (R1, R2) | 3 FAIL, 3 PASS (exit 1) | 6 PASS (exit 0) |
| G1 *Convert to EAXML* on `example.eatxt` | 3 `IS-ELEMENTARY`, 28 `xsi:nil` | 0, 0; nothing else changed |
| G2/G3 `defaults.eatxt` → EAXML → EATXT | (extra `isElementary false;` on `Omitted`) | `Omitted` unchanged; explicit `false`/`true` kept |
| G4 `example.eatxt` round trip | 3 extra `isElementary false;` | none; formatting differences only |
| G5 *New → EAtxt File* | no file, no message | file created, correct content, opened |

One more defect was found while testing: *Convert to EAXML…* exported the active editor's model
rather than the file that was right-clicked, and with no EATXT editor open it did nothing. It is fixed
in its own commit. See finding F5 in [`roundtrip/README.md`](roundtrip/README.md#findings).
