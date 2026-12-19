package org.bumble.eatxt.ui.outline;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EClass;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.EReference;
import org.eclipse.emf.ecore.EStructuralFeature;
import org.eclipse.emf.ecore.util.EcoreUtil;

/**
 * The rules of the EAtxt outline that do not depend on the UI, kept apart so that they can be
 * tested without a workbench.
 * <p>
 * In EAST-ADL a <em>prototype</em> (for example a {@code DesignFunctionPrototype}) is a typed
 * usage: it contains almost nothing itself and refers through its {@code type} reference to a type
 * (for example a {@code DesignFunctionType}) that contains the ports, connectors and parts. The
 * default Xtext outline follows only containment, so it stops at every prototype. The EAtxt
 * outline shows the content of the type below the prototype, as EATOP's model explorer does.
 * <p>
 * An element that is shown below a prototype because it belongs to the prototype's type is called
 * an <em>instance element</em> here. It is identified by an <em>anchor</em> (an element of the
 * edited file) and a <em>path</em> of steps from the anchor: {@link #TYPE_STEP} goes from a
 * prototype to its type, a number {@code i >= 0} goes to the {@code i}-th element of
 * {@link EObject#eContents()}.
 * <p>
 * The methods that follow {@code type} references come in two forms: one resolves them with EMF
 * ({@link #getType(EObject)}), the other takes a {@code typeResolver}. The outline passes a
 * resolver that can also link references inside files that the EAtxt scope provider loaded on its
 * own (see {@code EatxtOutlineTreeProvider#resolveType}).
 */
public final class EatxtOutlineStructure {

	/** Path step from a prototype to its type. */
	public static final int TYPE_STEP = -1;

	private static final String TYPE_REFERENCE = "type";
	private static final String PART_REFERENCE = "part";

	private EatxtOutlineStructure() {
	}

	/**
	 * Returns the reference from a prototype class to its type, or {@code null} if instances of
	 * {@code eClass} are not prototypes. A prototype class has a single-valued, non-containment
	 * reference {@code type} to a class that contains parts. In EAST-ADL 2.2 these are
	 * {@code AnalysisFunctionPrototype}, {@code DesignFunctionPrototype},
	 * {@code HardwareComponentPrototype}, {@code ErrorModelPrototype} and
	 * {@code BehaviorConstraintPrototype}. Ports and data prototypes also have a {@code type}, but
	 * it points to a data type, which is not expanded (EATOP does not expand it either).
	 */
	public static EReference getTypeReference(EClass eClass) {
		EStructuralFeature feature = eClass.getEStructuralFeature(TYPE_REFERENCE);
		if (!(feature instanceof EReference)) {
			return null;
		}
		EReference reference = (EReference) feature;
		if (reference.isContainment() || reference.isMany()) {
			return null;
		}
		EStructuralFeature part = reference.getEReferenceType().getEStructuralFeature(PART_REFERENCE);
		if (part instanceof EReference && ((EReference) part).isContainment()) {
			return reference;
		}
		return null;
	}

	/** Whether {@code element} is a prototype in the sense of {@link #getTypeReference(EClass)}. */
	public static boolean isPrototype(EObject element) {
		return element != null && getTypeReference(element.eClass()) != null;
	}

	/**
	 * Returns the resolved type of a prototype, or {@code null} if {@code element} is not a
	 * prototype or its type is not set or cannot be resolved.
	 */
	public static EObject getType(EObject element) {
		if (element == null) {
			return null;
		}
		EReference reference = getTypeReference(element.eClass());
		if (reference == null) {
			return null;
		}
		Object value = element.eGet(reference, true);
		if (value instanceof EObject && !((EObject) value).eIsProxy()) {
			return (EObject) value;
		}
		return null;
	}

	/**
	 * Whether the content of the type of {@code element} is to be shown below it.
	 * <p>
	 * It is not shown when the type is unresolved or empty, and not when that would repeat a type
	 * forever: when {@code element} lies inside its own type (a type that contains a prototype of
	 * itself) or when the type is already expanded further up the same branch
	 * ({@code expandedTypes}, for types that contain each other).
	 *
	 * @param expandedTypes URIs of the types whose content is already shown on the path from the
	 *                      edited file to {@code element}
	 */
	public static boolean canExpandType(EObject element, Collection<URI> expandedTypes) {
		return canExpandType(element, expandedTypes, EatxtOutlineStructure::getType);
	}

	/** {@link #canExpandType(EObject, Collection)} with the given way of resolving types. */
	public static boolean canExpandType(EObject element, Collection<URI> expandedTypes,
			Function<EObject, EObject> typeResolver) {
		EObject type = typeResolver.apply(element);
		if (type == null || type.eContents().isEmpty()) {
			return false;
		}
		URI typeUri = EcoreUtil.getURI(type);
		if (expandedTypes.contains(typeUri)) {
			return false;
		}
		// Compare by URI: the type may be a copy of the same element in another resource set.
		for (EObject container = element.eContainer(); container != null; container = container.eContainer()) {
			if (typeUri.equals(EcoreUtil.getURI(container))) {
				return false;
			}
		}
		return true;
	}

	/**
	 * URIs of the elements that contain {@code element}: the starting value of the expanded types
	 * for a prototype of the edited file. A prototype inside the definition of type {@code T} thus
	 * never shows {@code T} again, not even through other types ({@code T} contains a part of type
	 * {@code U}, which contains a part of type {@code T}).
	 */
	public static Set<URI> enclosingUris(EObject element) {
		Set<URI> result = new HashSet<>();
		for (EObject container = element.eContainer(); container != null; container = container.eContainer()) {
			result.add(EcoreUtil.getURI(container));
		}
		return result;
	}

	/** Follows {@code path} from {@code anchor}; {@code null} if a step does not exist (any more). */
	public static EObject follow(EObject anchor, int[] path) {
		return follow(anchor, path, EatxtOutlineStructure::getType);
	}

	/** {@link #follow(EObject, int[])} with the given way of resolving types. */
	public static EObject follow(EObject anchor, int[] path, Function<EObject, EObject> typeResolver) {
		EObject current = anchor;
		for (int step : path) {
			if (current == null) {
				return null;
			}
			if (step == TYPE_STEP) {
				current = typeResolver.apply(current);
			} else {
				List<EObject> contents = current.eContents();
				current = step >= 0 && step < contents.size() ? contents.get(step) : null;
			}
		}
		return current;
	}

	/** Returns {@code path} extended by {@code steps}. */
	public static int[] append(int[] path, int... steps) {
		int[] result = new int[path.length + steps.length];
		System.arraycopy(path, 0, result, 0, path.length);
		System.arraycopy(steps, 0, result, path.length, steps.length);
		return result;
	}
}
