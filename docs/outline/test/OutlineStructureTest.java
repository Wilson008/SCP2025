import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.bumble.eatxt.EatxtRuntimeModule;
import org.bumble.eatxt.ui.outline.EatxtOutlineStructure;
import org.eclipse.eatop.eastadl22.Eastadl22Package;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EAttribute;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EClassifier;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EPackage;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.util.FeatureMap;
import org.eclipse.xtext.linking.impl.XtextLinkingDiagnostic;
import org.eclipse.xtext.naming.IQualifiedNameProvider;
import org.eclipse.xtext.resource.IResourceFactory;
import org.eclipse.xtext.resource.XtextResourceSet;
import org.eclipse.xtext.scoping.IScope;
import org.eclipse.xtext.scoping.IScopeProvider;
import org.eclipse.xtext.scoping.Scopes;
import org.eclipse.xtext.scoping.impl.AbstractDeclarativeScopeProvider;
import org.eclipse.xtext.serializer.tokens.SerializerScopeProviderBinding;

import com.google.inject.Guice;
import com.google.inject.Inject;
import com.google.inject.Injector;
import com.google.inject.name.Names;
import com.google.inject.util.Modules;

/**
 * Headless test of the outline rules in {@link EatxtOutlineStructure} (arXiv:2312.10250, section
 * 4.4). It needs no workbench: it compiles against the plug-ins of an unpacked EATXT package and
 * tests the {@code EatxtOutlineStructure} class inside that package.
 * <p>
 * The models are parsed with the package's EAtxt parser. The EAtxt scope provider needs a running
 * workspace, so references are resolved here by qualified name over all loaded files (the same
 * names the scope provider uses).
 * <p>
 * The outline is built with the same steps as {@code EatxtOutlineTreeProvider}: containment
 * children, then the content of the type for prototypes. Instance nodes are marked with "~".
 * <p>
 * Usage: {@code OutlineStructureTest <expected-outline.txt> <actual-output.txt> <model.eatxt...>}
 */
public class OutlineStructureTest {

	/** Resolves every cross-reference by qualified name over all resources of the resource set. */
	public static class QualifiedNameScopeProvider implements IScopeProvider {
		@Inject
		private IQualifiedNameProvider names;

		@Override
		public IScope getScope(EObject context, EReference reference) {
			List<EObject> candidates = new ArrayList<>();
			for (Resource resource : context.eResource().getResourceSet().getResources()) {
				for (Iterator<EObject> it = resource.getAllContents(); it.hasNext();) {
					EObject o = it.next();
					if (reference.getEReferenceType().isInstance(o) && names.getFullyQualifiedName(o) != null) {
						candidates.add(o);
					}
				}
			}
			return Scopes.scopeFor(candidates, names::getFullyQualifiedName, IScope.NULLSCOPE);
		}
	}

	private static final List<String> failures = new ArrayList<>();
	private static int checks;

	private static void check(boolean ok, String what) {
		checks++;
		System.out.println((ok ? "PASS  " : "FAIL  ") + what);
		if (!ok) {
			failures.add(what);
		}
	}

	public static void main(String[] args) throws Exception {
		Path expectedFile = Paths.get(args[0]);
		Path actualFile = Paths.get(args[1]);

		org.eclipse.xtext.common.TerminalsStandaloneSetup.doSetup();
		EPackage.Registry.INSTANCE.put(Eastadl22Package.eNS_URI, Eastadl22Package.eINSTANCE);
		Injector injector = Guice.createInjector(Modules.override(new EatxtRuntimeModule()).with(binder -> {
			binder.bind(IScopeProvider.class).to(QualifiedNameScopeProvider.class);
			binder.bind(IScopeProvider.class).annotatedWith(SerializerScopeProviderBinding.class)
					.to(QualifiedNameScopeProvider.class);
			binder.bind(IScopeProvider.class)
					.annotatedWith(Names.named(AbstractDeclarativeScopeProvider.NAMED_DELEGATE))
					.to(QualifiedNameScopeProvider.class);
		}));

		// O1: exactly the five EAST-ADL prototype classes are expanded.
		Set<String> prototypeClasses = new TreeSet<>();
		collectPrototypeClasses(Eastadl22Package.eINSTANCE, prototypeClasses);
		Set<String> expectedClasses = new TreeSet<>(List.of("AnalysisFunctionPrototype", "BehaviorConstraintPrototype",
				"DesignFunctionPrototype", "ErrorModelPrototype", "HardwareComponentPrototype"));
		System.out.println("prototype classes: " + prototypeClasses);
		check(prototypeClasses.equals(expectedClasses),
				"O1 prototype classes are exactly " + expectedClasses + " (ports and data prototypes are not)");

		// Load all models into one resource set, as the scope provider sees the whole workspace.
		XtextResourceSet resourceSet = injector.getInstance(XtextResourceSet.class);
		resourceSet.getResourceFactoryRegistry().getExtensionToFactoryMap().put("eatxt",
				injector.getInstance(IResourceFactory.class));
		List<Resource> resources = new ArrayList<>();
		for (int i = 2; i < args.length; i++) {
			resources.add(resourceSet.getResource(URI.createFileURI(new File(args[i]).getAbsolutePath()), true));
		}
		for (Resource resource : resources) {
			EcoreUtil.resolveAll(resource);
			List<Resource.Diagnostic> syntaxErrors = new ArrayList<>();
			for (Resource.Diagnostic error : resource.getErrors()) {
				if (!(error instanceof XtextLinkingDiagnostic)) {
					syntaxErrors.add(error);
				}
			}
			check(syntaxErrors.isEmpty(), "O2 " + resource.getURI().lastSegment() + " parses without syntax errors "
					+ syntaxErrors);
		}

		StringBuilder outline = new StringBuilder();
		int[] instanceNodes = new int[1];
		for (Resource resource : resources) {
			outline.append("== ").append(resource.getURI().lastSegment()).append('\n');
			for (EObject root : resource.getContents()) {
				for (EObject top : root.eContents()) {
					realNode(top, 0, outline, instanceNodes);
				}
			}
		}
		Files.write(actualFile, outline.toString().getBytes(StandardCharsets.UTF_8));
		System.out.print(outline);

		String expected = new String(Files.readAllBytes(expectedFile), StandardCharsets.UTF_8).replace("\r\n", "\n");
		check(expected.equals(outline.toString()), "O3 the outline equals " + expectedFile.getFileName()
				+ " (actual written to " + actualFile + ")");
		check(instanceNodes[0] < 1000, "O4 recursion terminates: " + instanceNodes[0] + " instance nodes in total");

		Resource functions = find(resources, "wiper-functions.eatxt");
		EObject pFDA = byName(functions, "pFDA");
		EObject fda = byName(functions, "FDAWithController");
		EObject wiperCtrlBasic = byName(functions, "wiperCtrlBasic");
		EObject wipingCmd = byName(byName(functions, "WiperCtrlBasic"), "WipingCmd");
		check(EatxtOutlineStructure.getType(pFDA) == fda, "O5 the type of pFDA is FDAWithController");
		int index = fda.eContents().indexOf(wiperCtrlBasic);
		int port = EatxtOutlineStructure.getType(wiperCtrlBasic).eContents().indexOf(wipingCmd);
		int[] path = { EatxtOutlineStructure.TYPE_STEP, index, EatxtOutlineStructure.TYPE_STEP, port };
		check(EatxtOutlineStructure.follow(pFDA, path) == wipingCmd,
				"O6 the path pFDA > wiperCtrlBasic > WipingCmd leads to the port in WiperCtrlBasic");
		check(EatxtOutlineStructure.follow(pFDA, new int[] { EatxtOutlineStructure.TYPE_STEP, 99 }) == null,
				"O7 a path that no longer exists gives null instead of an exception");

		Resource hardware = find(resources, "wiper-hardware.eatxt");
		EObject pHDA = byName(functions, "pHDA");
		check(EatxtOutlineStructure.getType(pHDA) != null
				&& EatxtOutlineStructure.getType(pHDA).eResource() == hardware,
				"O8 the type of pHDA is resolved in the other file (wiper-hardware.eatxt)");

		Resource recursion = find(resources, "recursion.eatxt");
		EObject rec = byName(recursion, "Rec");
		check(!EatxtOutlineStructure.canExpandType(byName(rec, "inner"), Collections.emptySet()),
				"O9 a prototype inside its own type (Rec.inner) is not expanded");
		check(!EatxtOutlineStructure.canExpandType(byName(byName(recursion, "Top"), "dangling"), Collections.emptySet()),
				"O10 a prototype with an unresolvable type (Top.dangling) is not expanded");

		System.out.println(failures.isEmpty() ? "All " + checks + " checks passed."
				: failures.size() + " of " + checks + " checks failed.");
		System.exit(failures.isEmpty() ? 0 : 1);
	}

	/** A node of the edited file: containment children, then the content of the type. */
	private static void realNode(EObject element, int depth, StringBuilder out, int[] instanceNodes) {
		String text = text(element);
		Set<URI> enclosing = EatxtOutlineStructure.enclosingUris(element);
		if (text == null && isLeafAsDefault(element) && !EatxtOutlineStructure.canExpandType(element, enclosing)) {
			return;
		}
		line(out, depth, false, element, text);
		for (EObject child : element.eContents()) {
			realNode(child, depth + 1, out, instanceNodes);
		}
		if (EatxtOutlineStructure.canExpandType(element, enclosing)) {
			typeContent(element, depth + 1, enclosing, out, instanceNodes);
		}
	}

	private static void typeContent(EObject prototype, int depth, Set<URI> expanded, StringBuilder out,
			int[] instanceNodes) {
		EObject type = EatxtOutlineStructure.getType(prototype);
		Set<URI> below = new HashSet<>(expanded);
		below.add(EcoreUtil.getURI(type));
		for (EObject child : type.eContents()) {
			instanceNode(child, depth, below, out, instanceNodes);
		}
	}

	/** An instance node: same rules, with the types expanded so far. */
	private static void instanceNode(EObject element, int depth, Set<URI> expanded, StringBuilder out,
			int[] instanceNodes) {
		String text = text(element);
		boolean leaf = element.eContents().isEmpty() && !EatxtOutlineStructure.canExpandType(element, expanded);
		if (text == null && leaf) {
			return;
		}
		instanceNodes[0]++;
		line(out, depth, true, element, text);
		for (EObject child : element.eContents()) {
			instanceNode(child, depth + 1, expanded, out, instanceNodes);
		}
		if (EatxtOutlineStructure.canExpandType(element, expanded)) {
			typeContent(element, depth + 1, expanded, out, instanceNodes);
		}
	}

	private static void line(StringBuilder out, int depth, boolean instance, EObject element, String text) {
		out.append("  ".repeat(depth)).append(instance ? "~ " : "").append(text == null ? "" : text);
		EObject type = EatxtOutlineStructure.getType(element);
		if (type != null) {
			out.append(" : ").append(text(type));
		}
		out.append(" [").append(element.eClass().getName()).append("]\n");
	}

	/** The label text of EatxtLabelProvider: shortName, else name, else the first suitable attribute. */
	private static String text(EObject element) {
		EAttribute feature = null;
		for (EAttribute attribute : element.eClass().getEAllAttributes()) {
			if (!attribute.isMany() && attribute.getEType().getInstanceClass() != FeatureMap.Entry.class) {
				if ("shortName".equalsIgnoreCase(attribute.getName()) || "name".equalsIgnoreCase(attribute.getName())) {
					feature = attribute;
					break;
				} else if (feature == null) {
					feature = attribute;
				} else if (attribute.getEAttributeType().getInstanceClass() == String.class
						&& feature.getEAttributeType().getInstanceClass() != String.class) {
					feature = attribute;
				}
			}
		}
		Object value = feature == null ? null : element.eGet(feature);
		return value == null ? null : value.toString();
	}

	/** DefaultOutlineTreeProvider._isLeaf: no containment feature is set. */
	private static boolean isLeafAsDefault(EObject element) {
		for (EReference containment : element.eClass().getEAllContainments()) {
			if (element.eIsSet(containment)) {
				return false;
			}
		}
		return true;
	}

	private static void collectPrototypeClasses(EPackage ePackage, Set<String> result) {
		for (EClassifier classifier : ePackage.getEClassifiers()) {
			if (classifier instanceof EClass && !((EClass) classifier).isAbstract()
					&& EatxtOutlineStructure.getTypeReference((EClass) classifier) != null) {
				result.add(classifier.getName());
			}
		}
		for (EPackage sub : ePackage.getESubpackages()) {
			collectPrototypeClasses(sub, result);
		}
	}

	private static Resource find(List<Resource> resources, String name) {
		for (Resource resource : resources) {
			if (resource.getURI().lastSegment().equals(name)) {
				return resource;
			}
		}
		throw new IllegalArgumentException(name);
	}

	private static EObject byName(Resource resource, String name) {
		for (Iterator<EObject> it = resource.getAllContents(); it.hasNext();) {
			EObject o = it.next();
			if (name.equals(text(o))) {
				return o;
			}
		}
		throw new IllegalArgumentException(name);
	}

	private static EObject byName(EObject container, String name) {
		for (EObject o : container.eContents()) {
			if (name.equals(text(o))) {
				return o;
			}
		}
		throw new IllegalArgumentException(name);
	}
}
