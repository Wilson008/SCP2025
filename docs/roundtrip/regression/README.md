# Regression tests for the manual-test issues

Two issues were found when testing the Windows package by hand (2026-12-18). They are described,
with root causes, in [`../../deployment-reproduction.md`, section 7](../../deployment-reproduction.md#7-issues-found-in-manual-testing-of-the-package)
and in finding F4 of [`../README.md`](../README.md#findings). This folder holds the tests that guard
the fixes.

| Issue | Symptom | Guarded by |
|---|---|---|
| 1 | EATXT → EAXML → EATXT added `isElementary false;` to every `DesignFunctionType` | `run-regression.ps1` (R1, R2), GUI steps G1–G4 |
| 2 | *New → EAtxt File* finished without creating a file and without an error | GUI step G5 |
| F5 | *Convert to EAXML…* exported the active editor, not the right-clicked file | GUI step G6 |

## Automated check: `run-regression.ps1`

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
.\run-regression.ps1 -Eatxt C:\path\to\unpacked\eatxt
```

`-Eatxt` is the unpacked Windows package, the folder that contains `eatxt.exe`. It needs a JDK 17
or newer, from `JAVA_HOME` or on `PATH`. The script needs no Eclipse and no build. It compiles
[`EaxmlRegression.java`](EaxmlRegression.java) against the package's own plug-in jars. Then it parses
[`defaults.eatxt`](defaults.eatxt) and writes it with the package's EAXML writer, the same writer
*Convert to EAXML…* uses. Exit code 0 means every check passed.

`defaults.eatxt` has three `DesignFunctionType`s: `Omitted` (no `isElementary`), `ExplicitFalse`
(`isElementary false;`, the default value) and `ExplicitTrue` (`isElementary true;`).

| Check | Expectation |
|---|---|
| R1 | The export has no `IS-ELEMENTARY` for `Omitted`, `<IS-ELEMENTARY>false` for `ExplicitFalse`, `<IS-ELEMENTARY>true` for `ExplicitTrue`, and no `xsi:nil` elements |
| R2 | Reloading the export gives `isElementary` unset / set / set, and saving the reloaded model again gives a byte-identical file |

Result on the package before the fix: **3 FAIL** (R1 omitted, R1 `xsi:nil`, R2 reload), exit 1.
Result on the rebuilt package: **6 PASS**, exit 0.

`EaxmlRegression` can also be run by hand on any `.eatxt` or `.eaxml` file:
`java -cp <package>\plugins\*;eastadl22.jar;classes EaxmlRegression <outdir> <files…>`. It saves each
model as `<outdir>/<name>.eaxml` and prints, for every attribute that has a default value, the value
and whether it is set. It does **not** resolve cross-references (that needs the workspace scope
provider), so references are missing from its output. Use it for attributes only. For references,
use the GUI steps and [`../compare_eaxml.py`](../compare_eaxml.py).

## GUI steps

Run these in the unpacked package (`eatxt.exe`) with a new workspace. Use a project that contains only
the files under test, because the scope provider resolves references across the whole workspace.
Write the outputs outside the workspace.

| Step | Action | Expected |
|---|---|---|
| G1 | *Convert to EAXML…* on `example.eatxt` (from `eatxt/examples/org.bumble.eatxt.examples`) | No `IS-ELEMENTARY`, no `xsi:nil`; all 6 references written |
| G2 | *Convert to EAXML…* on `defaults.eatxt` | `IS-ELEMENTARY` only for `ExplicitFalse` (`false`) and `ExplicitTrue` (`true`) |
| G3 | *Convert to EAtxt…* on the G2 output | `isElementary false;` and `isElementary true;` kept; `Omitted` still has none |
| G4 | *Convert to EAtxt…* on the G1 output | No `isElementary` lines; differs from `example.eatxt` only in formatting |
| G5 | Right-click a project → *New → Other… → EAtxt File*; Name `wizardtest`, Package Name `WizardPackage`; *Finish* | `wizardtest.eatxt` is created in the selected folder, contains `EAPackage WizardPackage`, and opens in the editor |
| G6 | Open `example.eatxt` in an editor, then right-click `defaults.eatxt` → *Convert to EAXML…* | The dialog title names `defaults.eatxt`; the output is the `defaults` model (finding F5) |

Results on the rebuilt Windows package (`eatxt-1.0.0-win32.win32.x86_64.zip`, 2026-12-18): all
six steps passed. G1–G5 were first run before the F5 fix, with each file open in the active editor.
After the fix, G1 was repeated with no editor open, and G6 was run. Their outputs are
byte-identical to the earlier G1 and G2 exports.

* G1: 0 `IS-ELEMENTARY` and 0 `xsi:nil`, against 3 and 28 from the old package. The remaining output
  equals the old export (`../results/T1_step1.eaxml`) minus those lines.
* G3:
  ```
  DesignFunctionType Omitted {          -- no isElementary
  DesignFunctionType ExplicitFalse {
      isElementary false;
  DesignFunctionType ExplicitTrue {
      isElementary true;
  ```
* G4: the diff against the old round trip (`../results/T1_step2.eatxt`) is exactly the three
  removed `isElementary false;` lines.
* G5: the file was created and opened, with the content
  ```
  /*
   * This is an example model
   */
  EAPackage WizardPackage
  ```

On the old package, G5 created no file and showed nothing. The package now also contains
`org.eclipse.xtext.logging`, which gives log4j an appender that writes to the Eclipse log. Before,
log4j had none and printed `log4j:WARN No appenders could be found`, so the wizard's exception was
lost. No failing wizard run was made with the new package, so this part is not tested end-to-end.
