package app.orcinus.shadow.storage.api

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * The files an OBJ file names beside it: the MTL files of its "mtllib"
 * statements, which load_obj() looks for in the OBJ file's folder, and the
 * texture of every material of theirs ("map_Kd"), which
 * obj_to_textured_mesh() looks for there too, a name at a time without
 * regard to case. The desktop app finds them on the disk; Android gives the
 * app the one document the user picked, and the app brings them beside its
 * copy of the OBJ file itself, from a folder the user grants or from the
 * archive the file came in.
 */
object ObjCompanions {
    /**
     * Brings the files the OBJ file [obj] names beside it: each MTL file that
     * is not there, then each texture of the MTL files there that is not, is
     * asked of [fetch] with its path from the OBJ file's folder, a name a
     * folder, and the file it is to be copied to, which [fetch] writes when
     * it finds it. Answers the names of the files still missing, as the
     * files give them, with no name twice.
     */
    fun complete(obj: File, fetch: (path: List<String>, target: File) -> Unit): List<String> {
        val folder = obj.parentFile ?: return emptyList()
        val missing = LinkedHashSet<String>()
        val libraries = obj.inputStream().buffered().use(::materialLibraries)
        for (library in libraries.distinct()) {
            val path = materialPath(library) ?: continue
            // load_obj(): dir + "/" + mtl_name, which must exist as it is named.
            val target = File(folder, path.joinToString("/"))
            if (!target.isFile) fetchQuietly(fetch, path, target)
            if (!target.isFile) {
                missing += library
                continue
            }
            val textures = try {
                target.inputStream().buffered().use(::textures)
            } catch (error: IOException) {
                continue
            }
            for (texture in textures.distinct()) {
                val texturePath = texturePath(texture) ?: continue
                if (resolve(folder, texturePath) != null) continue
                fetchQuietly(fetch, texturePath, File(folder, texturePath.joinToString("/")))
                if (resolve(folder, texturePath) == null) missing += texture
            }
        }
        return missing.toList()
    }

    /**
     * The fetch of [complete] for the OBJ file at [objEntry] of [zip]: a
     * file named beside it is the entry at that path from the entry's folder,
     * found a name at a time as [resolve] finds a file.
     */
    fun fromZip(zip: ZipFile, objEntry: String): (path: List<String>, target: File) -> Unit {
        val entries = zip.entries().asSequence().filter { !it.isDirectory }.associateBy { it.name.replace('\\', '/') }
        val base = objEntry.replace('\\', '/').substringBeforeLast('/', "").split('/').filter { it.isNotEmpty() }
        return { path, target ->
            val name = match(entries.keys, base + path)
            val entry = name?.let(entries::get)
            if (entry != null) {
                target.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
        }
    }

    /**
     * The path of an MTL file an OBJ file names, a name a folder, from the
     * OBJ file's folder; null for an absolute one, which is not the
     * document's neighbour, or one that leaves the folder.
     */
    fun materialPath(name: String): List<String>? = relative(name.split('/'))

    /**
     * The path of a texture an MTL file names from the OBJ file's folder,
     * with Windows' separators too (portable_path_copy()); null for an
     * absolute one, which the device has not, or one that leaves the folder.
     */
    fun texturePath(name: String): List<String>? {
        val portable = name.replace('\\', '/')
        // looks_like_windows_absolute_path()
        if (portable.length >= 3 && portable[0].isLetter() && portable[1] == ':' && portable[2] == '/') return null
        return relative(portable.split('/'))
    }

    private fun relative(parts: List<String>): List<String>? {
        if (parts.firstOrNull()?.isEmpty() == true && parts.size > 1) return null
        val path = ArrayList<String>()
        for (part in parts) {
            when (part) {
                "", "." -> Unit
                ".." -> if (path.isEmpty()) return null else path.removeAt(path.lastIndex)
                else -> path += part
            }
        }
        return path.takeIf { it.isNotEmpty() }
    }

    /**
     * resolve_existing_relative_path_case_insensitive(): the file at [path]
     * from [folder], each name the one of that name or, failing it, the only
     * one of that name without regard to case (find_child_case_insensitive());
     * null when there is none.
     */
    fun resolve(folder: File, path: List<String>): File? {
        var current = folder
        for (part in path) {
            val exact = File(current, part)
            current = if (exact.exists()) {
                exact
            } else {
                val lower = part.asciiLowercase()
                current.listFiles()?.filter { it.name.asciiLowercase() == lower }?.singleOrNull() ?: return null
            }
        }
        return current.takeIf { it.isFile }
    }

    /** [resolve] among [names], the paths of an archive's files. */
    private fun match(names: Set<String>, path: List<String>): String? {
        val wanted = path.joinToString("/")
        if (wanted in names) return wanted
        val lower = wanted.asciiLowercase()
        return names.filter { it.asciiLowercase() == lower }.singleOrNull()
    }

    /**
     * ObjParser::objparse()'s "mtllib" statements: the rest of the line
     * after the keyword and the blanks that follow it, as it is.
     */
    fun materialLibraries(obj: InputStream): List<String> {
        val libraries = mutableListOf<String>()
        forEachLine(obj, 'm') { line ->
            if (line.startsWith(MTLLIB)) libraries += line.substring(MTLLIB.length).trimStart(' ', '\t')
        }
        return libraries
    }

    /**
     * ObjParser::mtlparse(): the "map_Kd" of every material ("newmtl") the
     * MTL file defines, by mtl_parse_texture_name(), a material defined anew
     * taking the place of the one before; the materials without one name none.
     */
    fun textures(mtl: InputStream): List<String> {
        val textures = LinkedHashMap<String, String>()
        var material: String? = null
        forEachLine(mtl, 'n', 'm') { line ->
            when {
                line.startsWith(NEWMTL) -> {
                    val name = line.substring(NEWMTL.length).trimStart(' ', '\t')
                    material = name
                    textures.remove(name)
                    textures[name] = ""
                }
                line.startsWith(MAP_KD) -> material?.let { name ->
                    if (name in textures) textures[name] = textureName(line.substring(MAP_KD.length).trimStart(' ', '\t'))
                }
            }
        }
        return textures.values.filter { it.isNotEmpty() }
    }

    /**
     * mtl_parse_texture_name(): the texture after the options of a "map_Kd"
     * statement (-o, -s and -t with up to three numbers, -mm with two
     * arguments, -bm, -boost, -texres, -clamp, -blendu, -blendv, -cc,
     * -imfchan and -type with one); the whole value when an option is not
     * one of them or lacks its arguments.
     */
    fun textureName(value: String): String {
        val original = skipBlanks(value, 0)
        var current = original
        while (current < value.length && value[current] == '-') {
            val end = skipToken(value, current)
            val option = value.substring(current, end)
            current = end
            if (option == "-o" || option == "-s" || option == "-t") {
                var skipped = 0
                while (skipped < 3) {
                    val next = skipNumber(value, current) ?: break
                    current = next
                    skipped++
                }
                if (skipped == 0) return trimBlanks(value.substring(original))
                continue
            }
            val arguments = when (option) {
                "-mm" -> 2
                "-bm", "-boost", "-texres", "-clamp", "-blendu", "-blendv", "-cc", "-imfchan", "-type" -> 1
                else -> -1
            }
            if (arguments < 0) return trimBlanks(value.substring(original))
            // mtl_skip_required_tokens()
            for (argument in 0 until arguments) {
                current = skipBlanks(value, current)
                if (current >= value.length) return trimBlanks(value.substring(original))
                current = skipToken(value, current)
            }
            current = skipBlanks(value, current)
        }
        return trimBlanks(value.substring(current))
    }

    /** mtl_is_space() */
    private fun isBlank(char: Char) = char == ' ' || char == '\t' || char == '\r'

    private fun skipBlanks(value: String, from: Int): Int {
        var at = from
        while (at < value.length && isBlank(value[at])) at++
        return at
    }

    private fun skipToken(value: String, from: Int): Int {
        var at = from
        while (at < value.length && !isBlank(value[at])) at++
        return at
    }

    private fun trimBlanks(value: String): String = value.trim { isBlank(it) }

    /** mtl_skip_numeric_token(): a token strtod() reads whole, and the blanks after it; null for another. */
    private fun skipNumber(value: String, from: Int): Int? {
        val begin = skipBlanks(value, from)
        if (begin >= value.length) return null
        val end = skipToken(value, begin)
        if (!C_NUMBER.matches(value.substring(begin, end))) return null
        return skipBlanks(value, end)
    }

    /**
     * The lines of [input] that end with '\r' or '\n', the blanks before
     * them left out, as objparse() and mtlparse() split the file: a last line
     * without an end is not read. Only the lines that start with one of
     * [first] are decoded, as UTF-8, and handed to [action].
     */
    private inline fun forEachLine(input: InputStream, vararg first: Char, action: (String) -> Unit) {
        val buffer = ByteArray(1 shl 16)
        val line = ByteArrayOutputStream()
        var start = true
        var wanted = false
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return
            for (index in 0 until read) {
                val byte = buffer[index]
                val char = (byte.toInt() and 0xFF).toChar()
                if (char == '\r' || char == '\n') {
                    if (wanted) action(String(line.toByteArray(), Charsets.UTF_8))
                    line.reset()
                    start = true
                    wanted = false
                } else if (start) {
                    if (char != ' ' && char != '\t') {
                        start = false
                        wanted = char in first
                        if (wanted) line.write(byte.toInt())
                    }
                } else if (wanted) {
                    line.write(byte.toInt())
                }
            }
        }
    }

    /** ascii_lower_copy() */
    private fun String.asciiLowercase(): String = String(CharArray(length) { index -> this[index].let { if (it in 'A'..'Z') it + ('a' - 'A') else it } })

    private fun fetchQuietly(fetch: (List<String>, File) -> Unit, path: List<String>, target: File) {
        try {
            fetch(path, target)
        } catch (error: IOException) {
            target.delete()
        } catch (error: SecurityException) {
            target.delete()
        }
    }

    private const val MTLLIB = "mtllib"
    private const val NEWMTL = "newmtl"
    private const val MAP_KD = "map_Kd"

    /** What strtod() reads whole: a decimal or hexadecimal number, an infinity or a NaN. */
    private val C_NUMBER = Regex(
        "[+-]?(?:(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?|0[xX](?:[0-9a-fA-F]+\\.?[0-9a-fA-F]*|\\.[0-9a-fA-F]+)(?:[pP][+-]?\\d+)?|" +
            "[iI][nN][fF](?:[iI][nN][iI][tT][yY])?|[nN][aA][nN](?:\\([0-9A-Za-z_]*\\))?)",
    )
}
