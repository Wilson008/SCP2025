package org.bumble.eatxt.ui.handlers;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.Adapters;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.eatop.eastadl22.util.Eastadl22ResourceFactoryImpl;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.xmi.XMLResource;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.handlers.HandlerUtil;
import org.eclipse.ui.part.FileEditorInput;
import org.eclipse.xtext.resource.XtextResource;
import org.eclipse.xtext.resource.XtextResourceSet;
import org.eclipse.xtext.ui.editor.XtextEditor;
import org.eclipse.xtext.ui.editor.utils.EditorUtils;
import org.eclipse.xtext.ui.resource.IResourceSetProvider;
import org.eclipse.xtext.util.concurrent.IUnitOfWork;

import com.google.inject.Inject;

/**
 * Serialises an eatxt model as an EAXML file.
 * <p>
 * The model is the eatxt file selected in a view such as the Project Explorer. If that file is open in an editor, the
 * editor's content is exported (including unsaved changes); otherwise the file is loaded. Without such a selection, for
 * example when the command is run from the editor itself, the model of the active editor is exported.
 *
 * @author Jan-Philipp Steghöfer
 */
public class SerialiseAsEaxmlHandler extends AbstractHandler {

	@Inject
	private IResourceSetProvider resourceSetProvider;

	@Override
	public Object execute(ExecutionEvent event) throws ExecutionException {
		IWorkbenchWindow window = HandlerUtil.getActiveWorkbenchWindowChecked(event);
		Shell shell = window.getShell();
		try {
			IFile file = selectedFile(HandlerUtil.getCurrentSelection(event));
			if (file != null) {
				XtextEditor editor = openEditorFor(window.getActivePage(), file);
				if (editor != null) {
					exportEditor(shell, editor, file.getName());
				} else {
					exportFile(shell, file);
				}
				return null;
			}
			XtextEditor editor = EditorUtils.getActiveXtextEditor(event);
			if (editor != null && editor.getResource() instanceof IFile) {
				exportEditor(shell, editor, editor.getResource().getName());
			} else {
				MessageDialog.openInformation(shell, "Convert to EAXML",
						"Select one .eatxt file, or open it in an editor, to convert it to EAXML.");
			}
		} catch (OperationCanceledException e) {
			// Operation cancelled by user, no need to react
		} catch (Exception e) {
			e.printStackTrace();
			MessageDialog.openError(shell, "Error in EAXML export",
					"The EAXML file could not be written:\n\n" + e.getMessage());
		}
		return null;
	}

	/** The selected .eatxt file, or null if the selection is not exactly one such file. */
	private static IFile selectedFile(ISelection selection) {
		if (!(selection instanceof IStructuredSelection) || ((IStructuredSelection) selection).size() != 1) {
			return null;
		}
		IFile file = Adapters.adapt(((IStructuredSelection) selection).getFirstElement(), IFile.class);
		return file != null && "eatxt".equals(file.getFileExtension()) ? file : null;
	}

	private static XtextEditor openEditorFor(IWorkbenchPage page, IFile file) {
		if (page == null) {
			return null;
		}
		IEditorPart part = page.findEditor(new FileEditorInput(file));
		return part == null ? null : EditorUtils.getXtextEditor(part);
	}

	private void exportEditor(Shell shell, XtextEditor editor, String sourceName) {
		editor.getDocument().readOnly(new IUnitOfWork.Void<XtextResource>() {
			@Override
			public void process(XtextResource resource) throws Exception {
				export(shell, resource, sourceName);
			}
		});
	}

	private void exportFile(Shell shell, IFile file) throws Exception {
		// The project's resource set is set up like the editor's, so cross-references are resolved the same way.
		ResourceSet resourceSet = resourceSetProvider.get(file.getProject());
		Resource resource = resourceSet.getResource(URI.createPlatformResourceURI(file.getFullPath().toString(), true),
				true);
		export(shell, resource, file.getName());
	}

	private static void export(Shell shell, Resource resource, String sourceName) throws Exception {
		// Let user define the path to store the eaxml file
		FileDialog dialog = new FileDialog(shell, SWT.SAVE);
		dialog.setText("Convert " + sourceName + " to EAXML");
		dialog.setFilterExtensions(new String[] { "*.eaxml" });
		dialog.setFileName(sourceName.replaceFirst("\\.eatxt$", "") + ".eaxml");
		String result = dialog.open();
		if (result == null) {
			return;
		}
		URI uri = URI.createFileURI(result);
		// Resolve everything in the resource to make sure we have no proxies left lurking around.
		EcoreUtil.resolveAll(resource);

		// Let's get a resource set. We're using the Xtext version, but I am not sure that is necessary.
		XtextResourceSet resourceSet = new XtextResourceSet();

		// We need to make sure that EMF knows where to find the right resource factory
		resourceSet.getResourceFactoryRegistry().getExtensionToFactoryMap().put(Resource.Factory.Registry.DEFAULT_EXTENSION, new Eastadl22ResourceFactoryImpl());
		// We are now getting an instance of Eastadl22ResourceImpl here
		XMLResource xmlResource = (XMLResource) resourceSet.createResource(uri);
		// Add a copy: adding the editor's own objects would move them out of the
		// editor's resource, and a second export would then write an empty file.
		xmlResource.getContents().addAll(EcoreUtil.copyAll(resource.getContents()));
		// Calling save() will use the custom serialisation code. Serialise into memory
		// first so that a failure does not leave an empty or partial file behind.
		ByteArrayOutputStream buffer = new ByteArrayOutputStream();
		xmlResource.save(buffer, null);
		Files.write(new File(result).toPath(), buffer.toByteArray());
	}

}
