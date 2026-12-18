package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.ExternalDocumentReference
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.PlateState
import app.orcinus.shadow.storage.api.ModelCompanions
import app.orcinus.shadow.storage.api.ObjCompanions
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ObjCompanionsTest {
    private val obj = "# cube\nmtllib cube.mtl\n  mtllib\tsub/more.mtl\nv 0 0 0\nmtllib never.mtl"
    private val mtl = "newmtl Red\nmap_Kd -s 1 1 1 Textures\\Tex.PNG\r\nnewmtl Blue\n  map_Kd blue.png\nnewmtl Green\nmap_Kd green.png\nnewmtl Green\nKd 0 1 0\n"

    @Test
    fun `the OBJ file's MTL files and their textures are read as objparse() reads them`() {
        // The last line has no end, and objparse() does not read it.
        assertEquals(listOf("cube.mtl", "sub/more.mtl"), ObjCompanions.materialLibraries(obj.byteInputStream()))
        // Green defined anew has no texture.
        assertEquals(listOf("Textures\\Tex.PNG", "blue.png"), ObjCompanions.textures(mtl.byteInputStream()))
    }

    @Test
    fun `mtl_parse_texture_name() skips the options before the texture`() {
        assertEquals("tex.png", ObjCompanions.textureName("-o 0.5 -0.5 tex.png"))
        assertEquals("bump map.png", ObjCompanions.textureName("-bm 0.3 -mm 0 1 bump map.png "))
        assertEquals("1.png", ObjCompanions.textureName("-s 1 1 1 1.png"))
        // An option it does not know, or one without its numbers, keeps the whole value.
        assertEquals("-unknown x.png", ObjCompanions.textureName(" -unknown x.png"))
        assertEquals("-s abc t.png", ObjCompanions.textureName("-s abc t.png"))
    }

    @Test
    fun `a path that leaves the folder or starts at a root names no neighbour`() {
        assertEquals(listOf("textures", "a.png"), ObjCompanions.texturePath("./textures\\a.png"))
        assertEquals(listOf("a.png"), ObjCompanions.texturePath("textures/../a.png"))
        assertNull(ObjCompanions.texturePath("../a.png"))
        assertNull(ObjCompanions.texturePath("C:\\Users\\me\\a.png"))
        assertNull(ObjCompanions.materialPath("/sdcard/cube.mtl"))
    }

    @Test
    fun `an OBJ file unzipped from an archive takes its MTL file and texture with it`() {
        val root = Files.createTempDirectory("obj-companions").toFile()
        try {
            val archive = File(root, "cube.zip")
            ZipOutputStream(archive.outputStream()).use { zip ->
                for ((name, text) in listOf(
                    "model/cube.obj" to "mtllib cube.mtl\nusemtl Red\n",
                    "model/cube.mtl" to mtl,
                    "model/textures/tex.png" to "png",
                    "model/BLUE.png" to "blue",
                    "other/cube.mtl" to "newmtl Other\n",
                )) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                    zip.closeEntry()
                }
            }
            val folder = File(root, "unzipped").apply { mkdirs() }
            val copy = File(folder, "cube.obj").apply { writeText("mtllib cube.mtl\nusemtl Red\n") }
            val missing = ZipFile(archive).use { zip -> ObjCompanions.complete(copy, ObjCompanions.fromZip(zip, "model/cube.obj")) }
            assertEquals(emptyList(), missing)
            assertEquals(mtl, File(folder, "cube.mtl").readText())
            // The texture where the MTL file names it, which load_obj() finds as it is named.
            assertEquals("png", File(folder, "Textures/Tex.PNG").readText())
            assertEquals("blue", File(folder, "blue.png").readText())
            assertNotNull(ObjCompanions.resolve(folder, listOf("textures", "tex.png")))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `the files not found are named as the files name them`() {
        val folder = Files.createTempDirectory("obj-companions").toFile()
        try {
            val copy = File(folder, "cube.obj").apply { writeText(obj) }
            assertEquals(listOf("cube.mtl", "sub/more.mtl"), ObjCompanions.complete(copy) { _, _ -> })
            // The MTL file is there, and of its textures the one beside it in another case.
            File(folder, "cube.mtl").writeText(mtl)
            File(folder, "BLUE.PNG").writeText("blue")
            assertEquals(listOf("Textures\\Tex.PNG", "sub/more.mtl"), ObjCompanions.complete(copy) { _, _ -> })
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a load waits for the folder the user grants, and goes on without one`() = runBlocking {
        val repository = MemoryPlateRepository()
        val fetched = mutableListOf<ExternalDocumentReference?>()
        val companions = object : ModelCompanions {
            override suspend fun fetch(model: ModelPath, document: ExternalDocumentReference) = listOf("cube.mtl").also { fetched += null }

            override suspend fun fetch(model: ModelPath, document: ExternalDocumentReference, folder: ExternalDocumentReference) =
                emptyList<String>().also { fetched += folder }

            override fun folderOf(document: ExternalDocumentReference) = ExternalDocumentReference("content://folder")
        }
        val prompt = ObjCompanionsPrompt(companions, repository)
        val document = ExternalDocumentReference("content://cube.obj")

        // Another model asks nothing.
        prompt.complete(ModelPath("/imports/cube.stl"), "cube.stl", document)
        assertTrue(fetched.isEmpty())

        val granted = launch { prompt.complete(ModelPath("/imports/cube.obj"), "cube.obj", document) }
        val question = repository.state.first { it.objFolder != null }.objFolder
        assertEquals("cube.obj", question?.name)
        assertEquals(listOf("cube.mtl"), question?.missing)
        assertEquals(ExternalDocumentReference("content://folder"), question?.folder)
        prompt.answer(ExternalDocumentReference("content://tree"))
        granted.join()
        assertNull(repository.state.value.objFolder)
        assertEquals(listOf(null, ExternalDocumentReference("content://tree")), fetched)

        val skipped = launch { prompt.complete(ModelPath("/imports/cube.obj"), "cube.obj", document) }
        repository.state.first { it.objFolder != null }
        prompt.answer(null)
        skipped.join()
        assertEquals(listOf(null, ExternalDocumentReference("content://tree"), null), fetched)
    }

    private class MemoryPlateRepository : PlateRepository {
        private val flow = MutableStateFlow(PlateState())
        override val state: StateFlow<PlateState> = flow

        override fun update(transform: (PlateState) -> PlateState) {
            flow.value = transform(flow.value)
        }
    }
}
