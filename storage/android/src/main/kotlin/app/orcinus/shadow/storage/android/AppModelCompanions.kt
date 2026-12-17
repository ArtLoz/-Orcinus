package app.orcinus.shadow.storage.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.storage.api.ModelCompanions
import app.orcinus.shadow.storage.api.ObjCompanions
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The files an OBJ model names beside it, from the folders the system's
 * folder picker granted (ACTION_OPEN_DOCUMENT_TREE), whose access Android
 * persists. A folder holds a document when the provider names its documents
 * by their paths, as the device's storage does ("primary:Models/cube.obj"):
 * the files are then found from the document's own folder. The folder the
 * user picks for a document whose provider names it otherwise stands for
 * that document's folder.
 */
class AppModelCompanions(context: Context) : ModelCompanions {
    private val applicationContext = context.applicationContext

    override suspend fun fetch(model: ModelPath, document: ExternalDocumentReference): List<String> = withContext(Dispatchers.IO) {
        val uri = Uri.parse(document.value)
        val trees = try {
            applicationContext.contentResolver.persistedUriPermissions
                .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) && it.uri.authority == uri.authority }
                .map { it.uri }
        } catch (error: RuntimeException) {
            emptyList()
        }
        copyFrom(model) { path -> trees.firstNotNullOfOrNull { tree -> parentIn(tree, uri)?.let { find(tree, it, path) } } }
    }

    override suspend fun fetch(model: ModelPath, document: ExternalDocumentReference, folder: ExternalDocumentReference): List<String> =
        withContext(Dispatchers.IO) {
            val tree = Uri.parse(folder.value)
            try {
                applicationContext.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (error: SecurityException) {
                // A folder granted for now only: the files still come from it.
            }
            val uri = Uri.parse(document.value)
            val start = parentIn(tree, uri) ?: treeRoot(tree)
            copyFrom(model) { path -> start?.let { find(tree, it, path) } }
        }

    override fun folderOf(document: ExternalDocumentReference): ExternalDocumentReference? {
        val uri = Uri.parse(document.value)
        val parent = pathParent(uri, documentId(uri) ?: return null) ?: return null
        return try {
            ExternalDocumentReference(DocumentsContract.buildDocumentUri(uri.authority, parent).toString())
        } catch (error: RuntimeException) {
            null
        }
    }

    /** ObjCompanions.complete() of the copy at [model], each file copied from the document [find] finds for its path. */
    private fun copyFrom(model: ModelPath, find: (List<String>) -> Uri?): List<String> {
        val obj = File(model.value)
        if (!obj.isFile) return emptyList()
        return try {
            ObjCompanions.complete(obj) { path, target ->
                val source = find(path) ?: return@complete
                val input = try {
                    applicationContext.contentResolver.openInputStream(source)
                } catch (error: RuntimeException) {
                    // A provider tells a document that is gone, or that the app may not read, by throwing.
                    null
                } ?: return@complete
                target.parentFile?.mkdirs()
                input.use { stream -> target.outputStream().use { stream.copyTo(it) } }
            }
        } catch (error: IOException) {
            emptyList()
        }
    }

    /**
     * The document of [path] from the folder [parent] of [tree], each name
     * the one of that name or, failing it, the only one of that name without
     * regard to case (find_child_case_insensitive()); null when there is none.
     */
    private fun find(tree: Uri, parent: String, path: List<String>): Uri? {
        var current = parent
        for (name in path) {
            val children = children(tree, current) ?: return null
            current = children.firstOrNull { it.second == name }?.first
                ?: children.filter { it.second.lowercase() == name.lowercase() }.singleOrNull()?.first
                ?: return null
        }
        return DocumentsContract.buildDocumentUriUsingTree(tree, current)
    }

    /** The document ids and names in the folder [parent] of [tree]; null when the provider does not list them. */
    private fun children(tree: Uri, parent: String): List<Pair<String, String>>? = try {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        applicationContext.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    add(id to cursor.getString(1).orEmpty())
                }
            }
        }
    } catch (error: RuntimeException) {
        null
    }

    /** The id of the folder of [document] when [tree] holds it, as their paths tell; null otherwise. */
    private fun parentIn(tree: Uri, document: Uri): String? {
        if (tree.authority != document.authority) return null
        val root = treeRoot(tree) ?: return null
        val parent = pathParent(document, documentId(document) ?: return null) ?: return null
        val prefix = if (root.endsWith(':') || root.endsWith('/')) root else "$root/"
        return parent.takeIf { it == root || it.startsWith(prefix) }
    }

    private fun treeRoot(tree: Uri): String? = try {
        DocumentsContract.getTreeDocumentId(tree)
    } catch (error: RuntimeException) {
        null
    }

    /** The id of a document, of the picker's documents and of those found in a folder alike. */
    private fun documentId(document: Uri): String? = try {
        if (DocumentsContract.isDocumentUri(applicationContext, document)) DocumentsContract.getDocumentId(document) else null
    } catch (error: RuntimeException) {
        null
    }

    /**
     * The folder of a document whose id is its path: a document of the
     * device's storage ("primary:Models/cube.obj" in "primary:Models") or a
     * file of Downloads by its path ("raw:/storage/emulated/0/Download/...");
     * null for another id, such as Downloads' "msf:1234".
     */
    private fun pathParent(document: Uri, id: String): String? {
        val colon = id.indexOf(':')
        if (colon < 0) return null
        if (document.authority != EXTERNAL_STORAGE && !id.startsWith(RAW_PREFIX)) return null
        val slash = id.lastIndexOf('/')
        return when {
            slash > colon -> id.substring(0, slash)
            id.startsWith(RAW_PREFIX) -> null
            else -> id.substring(0, colon + 1)
        }
    }

    private companion object {
        const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
        const val RAW_PREFIX = "raw:"
    }
}
