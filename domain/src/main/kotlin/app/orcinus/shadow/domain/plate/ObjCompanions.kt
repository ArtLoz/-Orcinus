package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.ObjFolderQuestion
import app.orcinus.shadow.storage.api.ModelCompanions
import kotlinx.coroutines.CompletableDeferred

/**
 * The MTL files and textures an OBJ file names beside it, which load_obj()
 * and obj_to_textured_mesh() read from the OBJ file's folder: Android's
 * document picker gives the app the OBJ file alone. Before the load, they
 * are copied beside the app's copy from a folder the user granted before;
 * when some are still missing, the load waits on the plate while the user
 * grants the folder that holds them, whose access the app keeps, or goes
 * on without them, as the desktop app loads an OBJ file whose files are not there.
 */
class ObjCompanionsPrompt(
    private val companions: ModelCompanions,
    private val repository: PlateRepository,
) {
    private var reply: CompletableDeferred<ExternalDocumentReference?>? = null

    /** Brings the files of [model], the copy of [document] named [name], beside it, asking for their folder when needed. */
    suspend fun complete(model: ModelPath, name: String, document: ExternalDocumentReference) {
        if (!model.value.endsWith(OBJ, ignoreCase = true)) return
        val missing = companions.fetch(model, document)
        if (missing.isEmpty()) return
        val answer = CompletableDeferred<ExternalDocumentReference?>()
        reply = answer
        repository.update { it.copy(objFolder = ObjFolderQuestion(name, missing, companions.folderOf(document))) }
        val folder = try {
            answer.await()
        } finally {
            reply = null
            repository.update { it.copy(objFolder = null) }
        }
        if (folder != null) companions.fetch(model, document, folder)
    }

    /** The folder the user picked, or null for loading without the files. */
    fun answer(folder: ExternalDocumentReference?) {
        reply?.complete(folder)
    }

    private companion object {
        const val OBJ = ".obj"
    }
}
