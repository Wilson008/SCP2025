# EATXT: a textual syntax and editor for EAST-ADL

EATXT is a textual concrete syntax for EAST-ADL, a domain-specific language that describes
the architecture of automotive embedded systems. This repository contains its Xtext grammar
and the Eclipse plug-ins that make up the editor. You can convert models between EATXT
(`.eatxt`) and the standard EAST-ADL XML format (`.eaxml`) in both directions.

> **These instructions supersede `User_Manual.pdf`.** The PDF contains statements that are no
> longer correct (for example "Java ≥ 11" and "install Sphinx/LSP4J manually"). The
> clean-machine reproduction behind these instructions is documented in
> [`docs/deployment-reproduction.md`](docs/deployment-reproduction.md).

## Quick start (no build needed)

Each [GitHub release](https://github.com/Wilson008/SCP2025/releases) ships ready-to-run packages.
They are a complete Eclipse-based application with EATXT and a Java 17 runtime built in. You
need neither Java, nor Eclipse, nor Xtext, nor this source code.

| Platform | Download | Start |
|---|---|---|
| Windows x64 | `eatxt-1.0.0-win32.win32.x86_64.zip` | Unzip, then run `eatxt\eatxt.exe` |
| Linux x64 | `eatxt-1.0.0-linux.gtk.x86_64.tar.gz` | `tar xzf …`, then run `eatxt/eatxt` (needs GTK 3) |
| macOS (Intel; Apple Silicon via Rosetta 2) | `eatxt-1.0.0-macosx.cocoa.x86_64.tar.gz` | `tar xzf …`, then `xattr -cr EATXT.app` (the app is not signed), then open `EATXT.app` |

Unpack into a folder whose path you can write to. On Windows, do not use `C:\Program Files`.
`SHA256SUMS.txt` in the release lists the checksums.

1. Start EATXT and choose a workspace folder.
2. *File → Import… → General → Existing Projects into Workspace*, root directory
   `examples` (inside the unpacked folder), tick *Copy projects into workspace*, *Finish*.
3. Open `example.eatxt`. Right-click a file → *Convert to EAXML…* / *Convert to EAtxt…*.

The Windows and Linux packages were tested on machines without Java; the macOS package is built
the same way but has **not** been tested (see
[`docs/deployment-reproduction.md`](docs/deployment-reproduction.md#6-phase-3-ready-to-run-packages-and-update-site)).

### Alternative: install into your own Eclipse

The release also contains `eatxt-update-site-….zip`, a p2 repository. In Eclipse **2023-06 or
newer** (an *Eclipse Modeling Tools* package is easiest) choose *Help → Install New Software… →
Add… → Archive…*, select the zip, tick *EATXT*, keep *Contact all update sites during install*
ticked (Xtext and EMF come from the Eclipse release site), finish and restart.

### Build the packages yourself

With JDK 17+ and Maven 3.9+ on the `PATH`:

```
cd eatxt
mvn clean verify
```

No extra settings are needed. `eatxt/.mvn/jvm.config` gives Maven's own JVM the
`--add-opens java.base/java.lang=ALL-UNNAMED` that `xtend-maven-plugin` 2.25 needs on Java 17.

This generates the Xtext code (no MWE2 run in an IDE needed), compiles all plug-ins and writes
the update site to `eatxt/releng/org.bumble.eatxt.p2/target/` and the three packages to
`eatxt/releng/org.bumble.eatxt.product/target/products/`. The first run downloads about 1.5 GB
and takes 5 to 10 minutes. `.github/workflows/build.yml` runs the same build on GitHub Actions and
attaches the results to a release when a `v*` tag is pushed.

## For developers: run from source in the Eclipse IDE

Only needed if you want to change the grammar or the editor.

### Requirements

| What | Version |
|---|---|
| Eclipse | **Eclipse Modeling Tools 2023-06 or newer** (https://www.eclipse.org/downloads/packages/). Verified with 2023-06 and 2025-06. |
| Java | **17 or newer.** The Eclipse packages above bundle a suitable Java runtime, so you do not have to install a JDK. If you do install one, Java 11 is **not** enough. |
| Xtext | Installed into Eclipse (see step 1). |
| Internet access | The first time, step 4 downloads about 1 GB of dependencies from `download.eclipse.org`. |
| Platform | Windows x64, Linux x64/aarch64, macOS **Intel**. The editor's target platform (Eclipse 2021-03) has no native SWT for **Apple-Silicon Macs**: there, use the macOS *x86_64* Eclipse package (runs under Rosetta 2). |

You do **not** need to install Sphinx, LSP4J, EMF or any other library yourself. Step 4
(the target platform) provides all of them in the right versions.

### Build and run the editor

1. **Install Xtext.** In Eclipse choose *Help → Install New Software…*, *Work with: --All
   Available Sites--*, tick *Modeling → Xtext Complete SDK*, then finish and restart.
   (*Help → Eclipse Marketplace…* → "Eclipse Xtext" works as well.)
2. **Get the code.**
   ```
   git clone https://github.com/Wilson008/SCP2025.git
   ```
   Or download the repository as a ZIP and extract it. Use a **new, empty Eclipse workspace**.
3. **Import the projects.** *File → Import… → General → Existing Projects into Workspace*,
   select the folder you cloned or extracted as *root directory*, keep *Search for nested
   projects* ticked, and import all 11 projects.
   *Lots of errors right after importing are expected.*
4. **Activate the target platform.** Open
   `org.bumble.eatxt.target/org.bumble.eatxt.target.target` and click **Set as Active Target
   Platform** (top right of the editor). Wait until *Resolving…* disappears from the status bar
   and the build has finished (several minutes the first time).
   *About 30 errors remain. They all say a type or package (`Abstract…`, `…Generated`) cannot be
   found, which is expected because that code is generated in the next step. An error
   `Unbound classpath container: 'JRE System Library [JavaSE-17]'` is not expected; see
   Troubleshooting.*
5. **Generate the language infrastructure.** In project `org.bumble.eatxt`, right-click
   `src/org/bumble/eatxt/GenerateEatxt.mwe2` → *Run As → MWE2 Workflow*. If Eclipse says
   *Errors exist in required project(s)*, click **Proceed**. The console should end with
   `Done.` after about a minute, and the *Problems* view should then show **0 errors**
   (warnings are fine).
6. **Start the editor.** Right-click project `org.bumble.eatxt` → *Run As → Eclipse
   Application*. (This uses the shared launch configuration *Launch Runtime Eclipse*.)
   A second Eclipse window opens. With a brand-new runtime workspace it may first show
   *"Could not find a valid configuration for Intro Part"*; this is harmless, click *OK*.
7. **Use it.** In the second Eclipse, create a project (*File → New → Project… → General →
   Project*) and a file ending in `.eatxt`, or import the example project
   `eatxt/examples/org.bumble.eatxt.examples` (`example.eatxt`, `example.eaxml`).
   Right-click a file and choose *Convert to EAXML…* / *Convert to EAtxt…* to convert between
   the two formats.

> **EAXML conversion notes.** The conversion preserves structure, attributes, cross-references and
> UUIDs in both directions (see [`docs/roundtrip/README.md`](docs/roundtrip/README.md)). Two known
> limitations:
> * *Convert to EAtxt* only accepts models that set every mandatory feature of the EAST-ADL
>   metamodel. Otherwise it shows an error naming the first missing feature and writes no file.
>   `docs/roundtrip/check_mandatory.py` lists all gaps beforehand.
> * Cross-references are resolved against **all** `.eatxt`/`.eaxml` files in the workspace. Do not
>   keep two copies of the same model in one workspace, or you will get duplicate names.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| Step 5 fails with `Couldn't resolve reference to JvmType 'EatxtMWE2MetaModelRegistrar'` | `org.bumble.eatxt` was not compiled. Check the *Problems* view: `src-gen` must exist (it ships as an empty folder), and the Java level must be 17 (see next rows). Then run *Project → Clean…* and repeat step 5. |
| Many new errors right after restarting Eclipse, and the error log says *Problems loading repositories* | A download of the target platform failed. Open the `.target` file and click *Reload Target Platform*. |
| `Unbound classpath container: 'JRE System Library [JavaSE-17]'` (in every project) | No Java 17+ runtime is registered. Under *Window → Preferences → Java → Installed JREs*, add a JDK 17 or newer (or use an Eclipse package that bundles one). |
| `Compiling for Java version '1.5'/'1.6' is no longer supported` | You are on an older version of this repository. Pull the latest version; all plug-ins now compile for Java 17. |
| Runtime Eclipse opens, but `.eatxt` files show *"unable to load class org.bumble.eatxt.ui.EatxtExecutableExtensionFactory"* | Step 5 did not run successfully. Fix that first. |
| The runtime Eclipse does not start on an Apple-Silicon Mac | See *Platform* above: use the x86_64 Eclipse package. |
| `NoClassDefFoundError: org/eclipse/eatop/serialization/SerializationFactory` | You are on an older version of this repository that lacks the plug-in `org.eclipse.eatop.serialization`. Pull the latest version. |
| `The import org.eclipse.sphinx … cannot be resolved` | The target platform is not active (step 4). Do **not** install Sphinx into your IDE. |

## Repository layout

* `eatxt/plugins/org.bumble.eatxt`: the grammar (`Eatxt.xtext`), the MWE2 workflow, and
  customised scoping, naming and value conversion
* `eatxt/plugins/org.bumble.eatxt.ide`, `….ui`, `….common`: generic IDE support and language
  server, the Eclipse editor UI with the EAXML conversion commands and the outline (which expands
  prototypes into the content of their types, see [`docs/outline/README.md`](docs/outline/README.md)),
  and the shared resource implementation
* `eatxt/plugins/org.eclipse.eatop.*`, `org.artop.eel.common`: the EAST-ADL 2.2 metamodel and
  supporting libraries (from Eclipse EATOP / Artop)
* `eatxt/pom.xml`, `eatxt/.mvn`, `eatxt/features`, `eatxt/releng/org.bumble.eatxt.{generator,p2,product}`:
  the Maven/Tycho build (generator, features, update site, packages)
* `eatxt/releng/org.bumble.eatxt.target`: the target platform (Eclipse 2021-03, Sphinx 0.11.2,
  LSP4J 0.12, Orbit)
* `eatxt/examples`: example models

## Citation

See [`eatxt/CITATION.cff`](eatxt/CITATION.cff).
