package app.orcinus.shadow.storage.api

import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.ModelPath

/**
 * The files an OBJ model names beside it (ObjCompanions), which the
 * document picker leaves out: it gives the app the one document the user
 * picked. They come from a folder the user grants, whose access the app
 * keeps for the loads after.
 */
interface ModelCompanions {
    /**
     * Copies the files [model], the app's copy of [document], names beside
     * it from the folders the user granted before that hold the document;
     * answers the names of those still missing.
     */
    suspend fun fetch(model: ModelPath, document: ExternalDocumentReference): List<String>

    /**
     * Keeps the access to [folder], which the user just picked for
     * [document], and copies from it the files [model] names that are not
     * beside it yet; answers the names of those still missing.
     */
    suspend fun fetch(model: ModelPath, document: ExternalDocumentReference, folder: ExternalDocumentReference): List<String>

    /** The folder that holds [document], for the folder picker to open in; null when its provider does not tell. */
    fun folderOf(document: ExternalDocumentReference): ExternalDocumentReference?
}
