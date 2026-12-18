package org.bumble.eatxt.ui.outline;

import java.util.Collections;
import java.util.Set;
import java.util.function.Function;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.swt.graphics.Image;
import org.eclipse.xtext.resource.XtextResource;
import org.eclipse.xtext.ui.editor.model.IXtextDocument;
import org.eclipse.xtext.ui.editor.outline.IOutlineNode;
import org.eclipse.xtext.ui.editor.outline.impl.EObjectNode;
import org.eclipse.xtext.util.ITextRegion;
import org.eclipse.xtext.util.concurrent.IUnitOfWork;

/**
 * Outline node of an instance element: an element that is shown below a prototype because it
 * belongs to the prototype's type (see {@link EatxtOutlineStructure}). The element may be defined
 * in the edited file or in another file.
 * <p>
 * Differences to a normal {@link EObjectNode}:
 * <ul>
 * <li>The element is found again through the anchor and the path, not through its own URI. A type
 * in another file was resolved by the EAtxt scope provider into a resource set of its own; looking
 * its content up by URI in the editor's resource set would load a second copy.</li>
 * <li>The full text region contains no offset. The "link with editor" action therefore never
 * selects an instance node for the cursor position and never asks for its children, so moving
 * the cursor does not expand instance trees.</li>
 * <li>The significant text region (where a click in the outline goes) is the element's own name
 * when it is defined in the edited file, otherwise that of the nearest node above it that has
 * one. A click never opens another file.</li>
 * </ul>
 */
public class EatxtInstanceNode extends EObjectNode {

	/** A text region that contains no offset. */
	private static final ITextRegion NOWHERE = new ITextRegion() {
		@Override
		public int getOffset() {
			return 0;
		}

		@Override
		public int getLength() {
			return 0;
		}

		@Override
		public ITextRegion merge(ITextRegion other) {
			return other;
		}

		@Override
		public boolean contains(ITextRegion other) {
			return false;
		}

		@Override
		public boolean contains(int offset) {
			return false;
		}
	};

	private final URI anchorUri;
	private final int[] path;
	private final Set<URI> expandedTypes;
	private final Function<EObject, EObject> typeResolver;

	/** The resource of the edited file while {@link #readOnly} runs, otherwise {@code null}. */
	private Resource documentResource;

	public EatxtInstanceNode(EObject element, IOutlineNode parent, Image image, Object text, boolean isLeaf,
			URI anchorUri, int[] path, Set<URI> expandedTypes, Function<EObject, EObject> typeResolver) {
		super(element, parent, image, text, isLeaf);
		this.anchorUri = anchorUri;
		this.path = path;
		this.expandedTypes = Collections.unmodifiableSet(expandedTypes);
		this.typeResolver = typeResolver;
	}

	/** URI of the element of the edited file that the path starts from. */
	public URI getAnchorUri() {
		return anchorUri;
	}

	/** Steps from the anchor to the element, see {@link EatxtOutlineStructure}. */
	public int[] getPath() {
		return path.clone();
	}

	/** URIs of the types whose content is shown on the branch down to this node. */
	public Set<URI> getExpandedTypes() {
		return expandedTypes;
	}

	/**
	 * The resource of the edited file, available to the tree provider while it creates the
	 * children of this node (which happens inside {@link #readOnly}).
	 */
	Resource getDocumentResource() {
		return documentResource;
	}

	@Override
	public ITextRegion getFullTextRegion() {
		return NOWHERE;
	}

	@Override
	public EObject getEObject(Resource resource) {
		EObject anchor;
		try {
			anchor = resource.getEObject(anchorUri.fragment());
		} catch (RuntimeException e) {
			// The document changed and the fragment no longer denotes an element.
			return null;
		}
		return EatxtOutlineStructure.follow(anchor, path, typeResolver);
	}

	@Override
	public <T> T readOnly(final IUnitOfWork<T, EObject> work) {
		IXtextDocument document = getDocument();
		if (document == null) {
			return null;
		}
		return document.tryReadOnly(new IUnitOfWork<T, XtextResource>() {
			@Override
			public T exec(XtextResource state) throws Exception {
				EObject element = getEObject(state);
				if (element == null) {
					return null;
				}
				documentResource = state;
				try {
					return work.exec(element);
				} finally {
					documentResource = null;
				}
			}
		});
	}
}
