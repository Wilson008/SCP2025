# Provenance of `org.eclipse.eatop.serialization`

This plug-in is **third-party code**. It was not written for this repository.

| | |
|---|---|
| Original author | itemis and others (2014), Eclipse EATOP project |
| Copied from | https://github.com/blended-modeling/eatxt, `plugins/org.eclipse.eatop.serialization`, commit `b2b6966` |
| License | Eclipse Public License. The source headers and `about.html` (EPL 1.0) were kept exactly as they were. The repository it came from, like this one, is distributed under EPL 2.0 (see `eatxt/LICENSE`). |

## Why it is here

The pre-compiled EAST-ADL 2.2 model in `org.eclipse.eatop.eastadl22/lib/eastadl22.jar` reads and
writes `.eaxml` files through `org.eclipse.eatop.serialization.SerializationFactory`. Without this
plug-in, loading or saving any `.eaxml` file fails with `NoClassDefFoundError`. See
`docs/deployment-reproduction.md`, sections 4.3 and 5.

## Changes made to the copy

Only the build configuration changed. The Java sources, `about.html`, `plugin.properties` and
`build.properties` are byte-identical to the original.

* `META-INF/MANIFEST.MF`: `Bundle-RequiredExecutionEnvironment` changed from `JavaSE-1.6` to `JavaSE-17`.
* `.classpath`: JRE container changed from `JavaSE-1.6` to `JavaSE-17`, marked as a module
  (`module=true`, like every other plug-in here) and limited to `java.base`
  (`limit-modules=java.base`). The code uses the JAXP/SAX/DOM APIs (`javax.xml.parsers`,
  `org.xml.sax`, `org.w3c.dom`). Through `org.eclipse.sphinx.emf` → `org.apache.xerces` it also
  receives Orbit's `javax.xml` 1.3.4 bundle, which contains those same packages. At Java 9+, JDT
  then reports *"The package org.xml.sax is accessible from more than one module: <unnamed>,
  java.xml"*. Limiting the JDK to `java.base` makes the compiler use the same `javax.xml` bundle
  that OSGi wires the plug-in to at runtime. (`javac --release 17 --limit-modules java.base`
  compiles the unchanged sources without errors.)
* `.settings/org.eclipse.jdt.core.prefs`: compiler compliance, source and target changed from `1.6`
  to `17`, with `--release` enabled. These match every other plug-in in this repository.
* `pom.xml` was not copied. It referenced a Maven parent POM that does not exist in this
  repository, and this repository does not use Maven.
