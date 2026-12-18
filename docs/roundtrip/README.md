# EAXML ↔ EATXT round-trip verification

Date: 2026-12-18. Build: branch `fix/clean-machine-deployment` with the restored
`org.eclipse.eatop.serialization` plug-in, built in a fresh Eclipse 2023-06 workspace (Java 17), with
the target platform `org.bumble.eatxt.target`. The MWE2 workflow ran, and the workspace had 0 errors
and 62 warnings.

## Summary

| | Result |
|---|---|
| Restored plug-in builds | **Yes**: in a clean workspace on Java 17, after one classpath adjustment (see `eatxt/plugins/org.eclipse.eatop.serialization/PROVENANCE.md`) |
| *Convert to EAXML…* (EATXT → EAXML) | **Works**. Before the plug-in was restored it failed with `NoClassDefFoundError` |
| *Convert to EAtxt…* (EAXML → EATXT) | **Works** for models that conform to the EAST-ADL 2.2 metamodel |
| Importing a project that contains `.eaxml` | **Works**. Before: "'Building' has encountered a problem" |
| Round-trip preserves structure, attributes, cross-references, UUIDs, order | **Yes**, for all three conforming test models (details below) |
| Round-trip is stable | **Yes**: after one cycle, both formats reach a byte-identical fixed point |
| Optional attributes that were omitted stay omitted | **Yes, since the F4 fix**. Before it, EATXT → EAXML → EATXT added `isElementary false;` to every `DesignFunctionType`. Explicitly written values, including the default (`isElementary false;`), are kept |
| Models that violate mandatory multiplicities | **Cannot be converted to EATXT** (by design of the grammar); see F1 |
| Defects found in the existing conversion handlers | F2 (a failed import left an empty file, with no message) and F3 (a second export from the same editor wrote an empty file): **both fixed and re-tested** |
| Defect found in the restored EAXML writer | F4 (unset optional attributes were written with their default value, or as `xsi:nil`): **fixed**; regression tests in [`regression/`](regression/README.md) |
| Empty EAXML elements (`<CATEGORY></CATEGORY>`, …) | **Not kept** by EAXML → EATXT → EAXML. Observation O1: a normalisation of empty strings to "not set", not classified as a defect; unchanged |
| Defect in *Convert to EAXML…* | F5: it exported the active editor's model, not the file that was right-clicked: **fixed and re-tested** |

## Method

The conversions were run through the real UI commands (*Convert to EAXML…* /
*Convert to EAtxt…*) in the runtime Eclipse. The scope provider resolves cross-references against
**all** `.eatxt`/`.eaxml` files in the workspace. To rule out cross-talk, the test project therefore
contained exactly one model at a time, and outputs were written outside the workspace.

Comparison was done on the EAXML side with [`compare_eaxml.py`](compare_eaxml.py). It identifies
every model element by its SHORT-NAME path (the path EAXML references use) and compares:

* **elements**: every element with a SHORT-NAME (path and type)
* **attributes**: every leaf value, e.g. `ACCURACY`, `DIRECTION`, `SYMBOL`, `TIME-EXP`
* **references**: every `*-REF` / `*-TREF`, with target path **and** target `TYPE`
* **uuids**: the UUID of every element
* **order**: the order of elements within each containment feature

Representations of "no value" (absent element, `<X></X>`, `<X xsi:nil="true"/>`, `UUID=""`) are
counted separately and are not treated as semantic differences. As a sanity check, comparing two
*different* models reports 48 differences.

[`check_mandatory.py`](check_mandatory.py) lists the elements that lack a feature the metamodel
(`eastadl22.ecore`) declares mandatory (lower bound ≥ 1).

## Test models

| Id | Model | Source | Size | Elements | References | UUIDs | Conforms? |
|---|---|---|---|---|---|---|---|
| T1 | `example.eatxt` | this repo, `eatxt/examples/…` | 875 B | 12 | 6 | 0 | yes |
| T2 | `example.eaxml` | this repo, `eatxt/examples/…` | 2.3 KB | 5 | 3 | 5 | yes |
| T3 | `BasicWW_Fcn+HW_Subset_2.2.eaxml` | `blended-modeling/eatxt` @ `b2b6966`, `examples/` | 71 KB | 104 | 152 | 3 (+15 empty) | **no**: 3 violations |
| T3r | T3 repaired with [`repair_basicww.py`](repair_basicww.py) | derived from T3 | 71 KB | 104 | 155 | 3 (+15 empty) | yes |
| T4 | `FMU_BBW_4Wheel_2.2EM.eaxml` | `blended-modeling/eatxt` @ `b2b6966`, `examples/` | 233 KB | 406 | 596 | — | **no**: 46 violations |

T3r adds exactly three references that the original lacks: `Real_float64.baseRangeable` →
`DataTypes/Numerical`, and the two ports `Wiping_HMI_rqst` and `WiperParkStatus_Global` get type
`DataTypes/Boolean`, the type the model's other HMI ports already use. Each target is an existing,
type-compatible element of the same model; the rest of the file is byte-for-byte unchanged. The
upstream models are not copied into this repository; the script regenerates T3r from the upstream file.

## Results

### T1: EATXT → EAXML → EATXT → EAXML

| Step | Output | Result |
|---|---|---|
| 1. *Convert to EAXML* on `example.eatxt` | [`T1_step1.eaxml`](results/T1_step1.eaxml) | All 6 cross-references written as typed EAXML references (`TYPE-TREF TYPE="EA-NUMERICAL"`, `FUNCTION-PORT-REF TYPE="FUNCTION-FLOW-PORT"`, …) |
| 2. *Convert to EAtxt* on step 1 | [`T1_step2.eatxt`](results/T1_step2.eatxt) | Opens with 0 problems; all references resolve. Differs from the original text in formatting and in an added `isElementary false;` on the 3 `DesignFunctionType`s. That addition was bug **F4**, since fixed: the step-1 file contains `<IS-ELEMENTARY>false` although `example.eatxt` does not set `isElementary`. With the fix, this step differs from the original in formatting only |
| 3. *Convert to EAXML* on step 2 | [`T1_step3.eaxml`](results/T1_step3.eaxml) | **Byte-identical to step 1** |

### T2: EAXML → EATXT → EAXML

| Step | Output | Result |
|---|---|---|
| 1. *Convert to EAtxt* on `example.eaxml` | [`T2_step1.eatxt`](results/T2_step1.eatxt) | All 5 UUIDs, 13 attribute values (floats, integers, `symbol ms`) and 3 references present; opens with 0 problems |
| 2. *Convert to EAXML* on step 1 | [`T2_step2.eaxml`](results/T2_step2.eaxml) | `compare_eaxml.py`: **EQUIVALENT**. Elements 5/5, attributes 13/13, references 3/3, UUIDs 5/5, order 5/5. The only representational difference is an added empty `<URI xsi:nil="true"/>` on 2 elements (no longer written since the F4 fix) |

### T3r: large model, EAXML → EATXT → EAXML → EATXT

| Step | Result |
|---|---|
| 1. *Convert to EAtxt* | 314-line `.eatxt`; opens with 0 problems; all references link |
| 2. *Convert to EAXML* on step 1 | `compare_eaxml.py`: **EQUIVALENT**. Elements 104/104, attributes 62/62, references 155/155, UUIDs 3/3, order within features 104/104 |
| 3. *Convert to EAtxt* on step 2 | **Byte-identical to step 1** |

Representation-only differences in step 2: 15 `UUID=""` attributes are dropped, a few empty
leaves are written as `xsi:nil` (no longer since the F4 fix), and in 2 `DesignFunctionType`s the `<PORTS>` container is now
written after `<CONNECTORS>`. The EATOP serializer always writes features in metamodel order; the
order of elements within each feature is unchanged.

```
python compare_eaxml.py T3r_BasicWW_repaired.eaxml T3r_step2.eaxml
elements   :  104 in original,  104 after round-trip, 0 differ
attributes :   62 in original,   62 after round-trip, 0 differ
references :  155 in original,  155 after round-trip, 0 differ
uuids      :    3 in original,    3 after round-trip, 0 differ
order      :  104 in original,  104 after round-trip, 0 differ
empty leaves: 423 in original, 413 after round-trip (15 only in original, 5 only after round-trip; not semantic)
RESULT: EQUIVALENT
```

## Findings

**F1: models that violate the metamodel cannot be converted to EATXT.** The grammar enforces the
lower bounds of `eastadl22.ecore`, for example `'baseRangeable' baseRangeable=[EANumerical] ';'` is
not optional. The serializer therefore refuses models that lack a mandatory feature. Both larger
upstream examples do lack some:

```
T3  BasicWW_Fcn+HW_Subset_2.2.eaxml    2 x FunctionFlowPort.type, 1 x RangeableValueType.baseRangeable
T4  FMU_BBW_4Wheel_2.2EM.eaxml        23 x FunctionFlowPort.type, 8 x EventFunction.eventKind,
                                       8 x FunctionTrigger.type, 7 x ExecutionTimeConstraint.stop
```

*Convert to EAtxt* stops at the first violation:
`RuntimeException: Could not serialize FunctionFlowPort: FunctionFlowPort.type is required to have a value`.
This is consistent behaviour for a language that encodes the metamodel's constraints. It does mean
that EATXT accepts only valid models. Run `check_mandatory.py` first to see every violation at once.
(The upstream examples `BasicWW_*.eaxml` without `_2.2` use the older EAST-ADL 2.1.12 namespace and
were not tested.)

**F2 (fixed): a failed *Convert to EAtxt* left an empty file and showed no error.** When
serialisation fails (F1), `ImportFromEaxmlHandler` has already created the target file. It leaves a
0-byte `.eatxt` behind and only logs the exception; the user sees nothing. Cause: `xtextResource.save()`
throws a `RuntimeException`, but the handler catches only `IOException`.

**F3 (fixed): exporting twice from the same open editor wrote an empty `.eaxml`.**
`SerialiseAsEaxmlHandler` calls `xmlResource.getContents().addAll(resource.getContents())`. That
*moves* the model out of the editor's resource, inside what is meant to be a read-only unit of
work. A second *Convert to EAXML* from the still-open editor (no edit in between) writes a 0-byte
file, with no message or log entry. Reproduced with T3r: the first export was 72,975 bytes, the
second 0.

F2 and F3 were in the existing UI code of `org.bumble.eatxt.ui`, not in the restored plug-in. They
were fixed in a separate commit:

* Both handlers now serialise into memory and write the file only when serialisation has succeeded.
  A failure therefore can no longer leave an empty or truncated file behind, and an existing target
  file stays as it was.
* `ImportFromEaxmlHandler` also catches `RuntimeException` and shows the serialiser's message in an
  error dialog.
* `SerialiseAsEaxmlHandler` exports `EcoreUtil.copyAll(...)` of the editor's contents, so the
  editor keeps its model.

Re-test (V4 workspace, rebuilt with 0 errors):

| Case | Before | After |
|---|---|---|
| *Convert to EAtxt* on the non-conforming T4, new target name | 0-byte file, no message | no file created; error dialog with the reason ([screenshot](f2-fixed-error-dialog.jpg)) |
| Same, target is an existing `.eatxt` | (would be truncated to 0 bytes) | file unchanged (same SHA-256); error dialog |
| *Convert to EAXML* twice from the same open T3r editor | 72,975 B, then 0 B | 72,975 B twice, byte-identical, and identical to the output of the old handler |
| *Convert to EAtxt* on T2 (regression) | — | byte-identical to the output of the old handler |

**F4 (fixed): the EAXML writer wrote attributes that were never set.** This was found in a manual
test of the Windows package: EATXT → EAXML → EATXT added `isElementary false;` to every
`DesignFunctionType`. The import side was correct. The Xtext serializer writes only attributes that
are set (`eIsSet`), and the value was set by the EAXML *reader*, because the EAXML file contained
`<IS-ELEMENTARY>false</IS-ELEMENTARY>`. Probes showed that the attribute was still unset in the
model handed to the writer, so the writer created the element.

Cause: in `ExtendedXMLPersistenceMappingSaveImpl.saveFeatures`, both feature loops register every
feature for element output *before* asking `shouldSaveFeature`. EMF's own `XMLSaveImpl` checks
first. The registration had been moved up deliberately (comment "BUG FIXED"). As a result, every
unset single-valued attribute was written: as its default value if it had one (`IS-ELEMENTARY`,
`ACTUAL-BINDING-TIME`, …), and as an empty `xsi:nil` element otherwise (`CATEGORY`, `NAME`, `URI`,
…).

Fix (in the restored plug-in, kept narrow): the loops now skip an attribute that is single-valued,
optional (lower bound 0) and not set, as EMF does. References, containments, multi-valued features
and comments go through the old path unchanged. Mandatory attributes are still always written. The
only one with a default is `EventFunction.eventKind`, which the grammar also requires.

Explicitly written defaults are kept, because all 17 optional single-valued attributes of
`eastadl22.ecore` that have a non-null default are `unsettable`, so EMF can tell "set to the default"
from "not set". The 17 attributes are `ArrayDatatype.maxLength`/`minLength`,
`ElectricalComponent.isActive`, `Feature.actualBindingTime`/`requiredBindingTime`,
`VariableElement.actualBindingTime`/`requiredBindingTime`, `FeatureLink.isBidirectional`,
`FunctionType.isElementary`, `HardwarePin.direction`/`isGround`, `HardwarePort.isShield`,
`IOHardwarePin.kind`, `LogicalPortConnector.busSpeed`/`kind`, `Node.executionRate` and
`RangeableValueType.significantDigits`. `isElementary false;` therefore survives EATXT → EAXML → EATXT,
and an omitted `isElementary` stays omitted.

Effect on the test models (headless writer, before → after; the in-memory models are identical, and
the fix only removes lines):

| Model | `xsi:nil` | `*-BINDING-TIME` | `IS-ELEMENTARY` | `EVENT-KIND` (mandatory) |
|---|---|---|---|---|
| T1 `example.eatxt` (GUI export) | 28 → 0 | — | 3 → 0 (none in the source) | — |
| T2 `example.eaxml` | 2 → 0 | — | — | — |
| T3r | 5 → 0 | — | — | — |
| T4 `FMU_BBW_4Wheel` (31 explicit in input) | 20 → 0 | 3 → 0 (0 in input) | 31 → 31 | 8 → 8 |

Tests: [`regression/README.md`](regression/README.md) (script `run-regression.ps1` and GUI steps
G1–G4). The `results/` files above predate the fix and still show the extra lines.

**F5 (fixed): *Convert to EAXML…* exported the active editor, not the selected file.** The
command is offered in the context menu of any `.eatxt` file. `SerialiseAsEaxmlHandler`, however,
took the model from `EditorUtils.getActiveXtextEditor(event)`. Right-clicking `b.eatxt` while the
editor of `a.eatxt` was active wrote `a`'s model under the name chosen for `b`. With no EATXT editor
open, the command did nothing and showed no message. This behaviour predated this branch.

Fix: the handler now exports the selected file. If that file is open in an editor, it uses the
editor's content, as before, so unsaved changes are included. Otherwise it loads the file in the
project's Xtext resource set (`IResourceSetProvider`), which resolves cross-references the same way
the editor does. The handler is now created through `EatxtExecutableExtensionFactory` so that the
provider can be injected. If the command runs without a selected `.eatxt` file, the active editor
is used, and if there is none, a message says what to select. The save dialog names the source
file and suggests `<name>.eaxml`.

Re-test (rebuilt Windows package):

| Case | Before | After |
|---|---|---|
| Right-click `example.eatxt`, no editor open | nothing happens | exported; byte-identical to the export from its open editor |
| Right-click `defaults.eatxt` while the editor of `example.eatxt` is active | `example`'s model written | `defaults`' model written; byte-identical to the export from its own editor |
| Right-click `example.eatxt` while its own editor is open | exported | exported, unchanged (same bytes) |

Exporting unsaved editor changes was not re-tested; that path is the same code as before.

## Observations (not defects)

These are behaviours that change the representation of a model but are not classified as defects.
The implementation was deliberately left unchanged.

**O1: empty EAXML elements disappear in EAXML → EATXT → EAXML.** This was found in a manual test
with `example.eaxml`. Its empty elements `<CATEGORY></CATEGORY>` (5), `<NAME></NAME>` (5),
`<TEXT></TEXT>` (2), `<MAX></MAX>` and `<MIN></MIN>` were missing from the round-tripped file.
`compare_eaxml.py` rates the two files **EQUIVALENT**: elements 5/5, attributes 13/13, references
3/3, UUIDs 5/5 and order 5/5 all match. The only other change is the added XML declaration. A second
cycle is byte-identical in both formats, so the result is stable.

*Can the EMF model tell "empty" from "not set"?* Yes. `category`, `name`, `text`, `uri`, `max` and
`min` are all optional, `unsettable` attributes of type `java.lang.String` (`Identifier`, `String`
and `Numerical` are all String data types). A headless probe against the package's own jars showed
this:

| Stage | Result |
|---|---|
| EAXML reader on `<CATEGORY></CATEGORY>` | `category = ""`, `eIsSet = true`. An absent element gives `null`, `eIsSet = false` |
| EAXML writer (EAXML → EAXML, without EATXT) | `""` is written as `<CATEGORY></CATEGORY>`; unset is not written. The distinction survives |
| EATXT serializer | `""` is not written for any of the six attributes; the output equals that of the unset model |

The information is therefore lost in the **EAXML → EATXT** step. After the round trip, the attribute
is unset (`null`) instead of `""`.

*Cause.* Two properties of EATXT itself, both present in the original 2025 sources:

1. `EatxtTransientValueService` treats an attribute whose value is `""` as transient, exactly like
   `null`, so the serializer skips it. This is a deliberate rule in that class.
2. The grammar cannot express most empty values anyway:
   * `category` and `name` are `Identifier`, which is the `ID` terminal.
   * `max` and `min` are `Numerical`, a set of number terminals.
   * Neither terminal matches an empty string.
   * Only `text` and `uri`, which use `STRING`, could be written as `text "";`.

Before the F4 fix, the writer wrote such attributes as `<CATEGORY xsi:nil="true"/>` (null). That is
a different representation, but the empty string was lost then too. F4 did not cause O1.

*Implications.*

* **EAST-ADL content.** Nothing is lost: an empty `category`, `name`, `text` or `uri` carries no
  information. An empty `MAX`/`MIN` is not a valid `Numerical` value at all, so it is arguably
  better dropped.
* **EMF level.** The models are not identical. `eIsSet` changes from `true` to `false`, and the
  getter returns `null` instead of `""`. A consumer that treats `""` and `null` differently, uses
  `eIsSet`, or compares the XML text will see a difference. Code that calls methods on the value
  without a null check could fail.
* **Classification.** O1 is classified as serialisation normalisation, not a defect.
  `compare_eaxml.py` likewise counts these as "empty leaves", not as semantic differences.
* **If it ever needs changing,** these are the options (none is implemented):
  * `text` and `uri` could keep `""` by narrowing the rule in `EatxtTransientValueService`.
  * `category`, `name`, `max` and `min` would need grammar changes, for example accepting `STRING`
    as well.

## Reproducing

1. Build as described in the top-level `README.md`, start the runtime Eclipse, and create a project
   that contains only the model under test.
2. Run the conversion command, and write the output **outside** the workspace.
3. Swap the output in as the only model and convert back.
4. `python compare_eaxml.py ORIGINAL.eaxml ROUNDTRIP.eaxml`

SHA-256 of the inputs used: `example.eatxt` `fc4e73e1…`, `example.eaxml` `1d0332dd…`,
`BasicWW_Fcn+HW_Subset_2.2.eaxml` `1b0eaa8f…`, T3r `a1f9ce35…`, `FMU_BBW_4Wheel_2.2EM.eaxml` `1b6ed00d…`.
