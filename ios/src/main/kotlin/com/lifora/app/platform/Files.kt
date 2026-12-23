@file:OptIn(ExperimentalForeignApi::class)

package com.lifora.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSItemProvider
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerConfigurationAssetRepresentationModeCompatible
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.QuickLook.QLPreviewController
import platform.QuickLook.QLPreviewControllerDataSourceProtocol
import platform.QuickLook.QLPreviewItemProtocol
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleActionSheet
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.UniformTypeIdentifiers.UTTypeJPEG
import platform.UniformTypeIdentifiers.UTTypePNG
import platform.darwin.NSInteger
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import java.io.File
import java.io.IOException
import java.io.data
import java.io.toBytes

/** A file the person picked. [bytes] reads it; call that away from the main thread. */
class Picked(val name: String, val type: String, val size: Long, val bytes: () -> ByteArray)

/** The iPhone keeps only a weak hold of what it reports to, so the answer to the page that is open now waits here. */
private var waiting: Any? = null

private fun show(page: UIViewController, answer: Any): Boolean {
    val top = topPage() ?: return false
    // on an iPad such a page hangs on a place of the screen
    page.popoverPresentationController?.let { p ->
        p.sourceView = top.view
        top.view.bounds.useContents { size.width to size.height }.let { (w, h) -> p.sourceRect = CGRectMake(w / 2, h / 2, 1.0, 1.0) }
        p.permittedArrowDirections = 0u
    }
    waiting = answer
    top.presentViewController(page, true, null)
    return true
}

private class FileAnswer(private val done: (List<NSURL>) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) { waiting = null; done(didPickDocumentsAtURLs.mapNotNull { it as? NSURL }) }
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) { waiting = null; done(emptyList()) }
}

private class PhotoAnswer(private val done: (List<Picked>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        waiting = null
        picker.dismissViewControllerAnimated(true, null)
        collect(didFinishPicking.mapNotNull { (it as? PHPickerResult)?.itemProvider }, emptyList())
    }

    /** One photo after the other; one that cannot be read (still in iCloud, no connection) says so when its bytes are asked for. */
    private fun collect(left: List<NSItemProvider>, got: List<Picked>) {
        val p = left.firstOrNull() ?: return done(got)
        val png = p.hasItemConformingToTypeIdentifier(UTTypePNG.identifier)
        val kind = if (png) UTTypePNG else if (p.hasItemConformingToTypeIdentifier(UTTypeJPEG.identifier)) UTTypeJPEG else UTTypeImage
        val name = (p.suggestedName ?: "Photo").let { if ('.' in it) it else it + if (png) ".png" else ".jpg" }
        p.loadDataRepresentationForTypeIdentifier(kind.identifier) { data, _ ->
            val f = Picked(name, if (png) "image/png" else "image/jpeg", data?.length?.toLong() ?: 0) { data?.toBytes() ?: throw IOException("no content") }
            dispatch_async(dispatch_get_main_queue()) { collect(left.drop(1), got + f) }
        }
    }
}

private fun picked(u: NSURL): Picked {
    val f = File(u.path.orEmpty())
    return Picked(f.name, UTType.typeWithFilenameExtension(f.extension)?.preferredMIMEType ?: "application/octet-stream", f.length()) { f.readBytes() }
}

/** Asks for files; the answer is empty when the person changes their mind. [types]: MIME types, all when empty. With [several], photos can be chosen too. */
@Composable
fun rememberFilePicker(types: List<String> = emptyList(), several: Boolean = false, onPicked: (List<Picked>) -> Unit): () -> Unit {
    val now = rememberUpdatedState(onPicked)
    return remember(several, types) {
        fun files() {
            // asCopy: the file is copied into the app, so it can be read later
            val page = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
            val answer = FileAnswer { l -> now.value(l.map(::picked)) }
            page.allowsMultipleSelection = several
            page.delegate = answer
            show(page, answer)
        }
        fun photos() {
            val c = PHPickerConfiguration()
            c.selectionLimit = 5
            c.filter = PHPickerFilter.imagesFilter
            c.preferredAssetRepresentationMode = PHPickerConfigurationAssetRepresentationModeCompatible
            val page = PHPickerViewController(c)
            val answer = PhotoAnswer { now.value(it) }
            page.delegate = answer
            show(page, answer)
        }
        {
            if (!several) files()
            else UIAlertController.alertControllerWithTitle(null, null, UIAlertControllerStyleActionSheet).let { ask ->
                ask.addAction(UIAlertAction.actionWithTitle("Photos", UIAlertActionStyleDefault) { photos() })
                ask.addAction(UIAlertAction.actionWithTitle("Files", UIAlertActionStyleDefault) { files() })
                ask.addAction(UIAlertAction.actionWithTitle("Cancel", UIAlertActionStyleCancel, null))
                show(ask, ask)
            }
        }
    }
}

/**
 * Asks where to save, then hands over where to write, or null when the person changed their mind. Writing throws when it fails.
 * The iPhone's page needs a file to put there, so an empty one goes first and is then written over.
 */
@Composable
fun rememberFileSave(@Suppress("UNUSED_PARAMETER") mime: String): (name: String, onPlace: (((ByteArray) -> Unit)?) -> Unit) -> Unit = remember {
    { name, onPlace ->
        val tmp = File(NSTemporaryDirectory(), name)
        val made = runCatching { tmp.delete(); tmp.writeBytes(byteArrayOf(32)) }.isSuccess
        val answer = FileAnswer { l ->
            onPlace(l.firstOrNull()?.let { to ->
                { bytes ->
                    val open = to.startAccessingSecurityScopedResource()
                    try { if (!bytes.data().writeToURL(to, false)) throw IOException("cannot write $name") } finally { if (open) to.stopAccessingSecurityScopedResource() }
                }
            })
        }
        val page = UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(tmp.path)), asCopy = false)
        page.delegate = answer
        if (!made || !show(page, answer)) onPlace(null)
    }
}

/** A folder for copies that are shown. */
fun openDir(ctx: PlatformContext): File = File(ctx.cacheDir, "open")

private class OneFile(private val url: NSURL) : NSObject(), QLPreviewControllerDataSourceProtocol {
    override fun numberOfPreviewItemsInPreviewController(controller: QLPreviewController): NSInteger = 1
    override fun previewController(controller: QLPreviewController, previewItemAtIndex: NSInteger): QLPreviewItemProtocol = url as QLPreviewItemProtocol
}

/** Shows [file] over the app; what the iPhone cannot show itself is offered to other apps. */
fun showFile(@Suppress("UNUSED_PARAMETER") ctx: PlatformContext, file: File, @Suppress("UNUSED_PARAMETER") type: String): Boolean {
    val url = NSURL.fileURLWithPath(file.path)
    if (!QLPreviewController.canPreviewItem(url as QLPreviewItemProtocol)) return UIActivityViewController(listOf(url), null).let { show(it, it) }
    val source = OneFile(url)
    return QLPreviewController().let { it.dataSource = source; show(it, source) }
}
