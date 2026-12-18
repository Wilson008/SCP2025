/*
 * Headless regression harness for the EAXML writer (org.eclipse.eatop.serialization).
 *
 * For every input file it writes <outdir>/<name>.eaxml:
 *   *.eatxt  parsed with the EATXT grammar, then saved as EAXML (what "Convert to EAXML" does)
 *   *.eaxml  loaded as EAXML and saved again (load/save cycle)
 * and reports, for every EAttribute with a default value, whether it is set in memory.
 *
 * It runs outside Eclipse against the plug-ins of a built EATXT package; see README.md.
 * Cross-references are not resolved (that needs the Eclipse platform), so reference elements
 * in the output differ from a real export. This does not affect which attributes are written.
 */
import java.io.*;
import java.nio.file.*;
import java.util.*;

import org.eclipse.eatop.eastadl22.Eastadl22Package;
import org.eclipse.eatop.eastadl22.util.Eastadl22ResourceFactoryImpl;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.*;
import org.eclipse.emf.ecore.resource.*;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.xmi.XMLResource;
import org.eclipse.xtext.parser.IParseResult;
import org.eclipse.xtext.parser.IParser;

import com.google.inject.Guice;
import com.google.inject.Injector;

public class EaxmlRegression {

	public static void main(String[] args) throws Exception {
		if (args.length < 2) {
			System.err.println("usage: EaxmlRegression <outdir> <file.eatxt|file.eaxml>...");
			System.exit(2);
		}
		org.eclipse.xtext.common.TerminalsStandaloneSetup.doSetup();
		EPackage.Registry.INSTANCE.put(Eastadl22Package.eNS_URI, Eastadl22Package.eINSTANCE);
		Injector injector = Guice.createInjector(new org.bumble.eatxt.EatxtRuntimeModule());
		IParser parser = injector.getInstance(IParser.class);

		Path outDir = Paths.get(args[0]);
		Files.createDirectories(outDir);
		for (int i = 1; i < args.length; i++) {
			Path in = Paths.get(args[i]);
			String name = in.getFileName().toString();
			List<EObject> roots;
			if (name.endsWith(".eatxt")) {
				try (Reader r = Files.newBufferedReader(in)) {
					IParseResult result = parser.parse(r);
					if (result.hasSyntaxErrors()) {
						throw new IllegalStateException(name + ": syntax errors");
					}
					roots = Collections.singletonList(result.getRootASTElement());
				}
			} else {
				Resource source = newResourceSet().getResource(URI.createFileURI(in.toAbsolutePath().toString()), true);
				roots = source.getContents();
			}
			report(name, roots);

			XMLResource target = (XMLResource) newResourceSet()
					.createResource(URI.createFileURI(outDir.resolve(name + ".eaxml").toAbsolutePath().toString()));
			target.getContents().addAll(new ArrayList<>(roots)); // move, do not copy: copying would resolve proxies
			ByteArrayOutputStream buffer = new ByteArrayOutputStream();
			target.save(buffer, null);
			Files.write(outDir.resolve(name + ".eaxml"), buffer.toByteArray());
		}
	}

	private static ResourceSet newResourceSet() {
		ResourceSet rs = new ResourceSetImpl();
		rs.getResourceFactoryRegistry().getExtensionToFactoryMap().put("*", new Eastadl22ResourceFactoryImpl());
		return rs;
	}

	/** Prints "file  Class.attribute = value (set|unset)" for attributes whose default is not null. */
	private static void report(String file, List<EObject> roots) {
		for (Iterator<EObject> it = EcoreUtil.getAllContents(roots); it.hasNext();) {
			EObject o = it.next();
			for (EAttribute a : o.eClass().getEAllAttributes()) {
				if (a.isMany() || a.isDerived() || a.isTransient() || a.getDefaultValue() == null) {
					continue;
				}
				System.out.println(file + "  " + o.eClass().getName() + "." + a.getName() + " = " + o.eGet(a)
						+ (o.eIsSet(a) ? "  (set)" : "  (unset)"));
			}
		}
	}
}
