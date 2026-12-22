package dev.fkr.properpcloud.desktop

import androidx.compose.ui.input.key.Key
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** List actions whose keys the user may change. They act on whichever pane has keyboard focus. */
enum class KeyAction(val id: String, val label: String) {
    SELECT_NEXT("select_next", "Select next"),
    SELECT_PREVIOUS("select_previous", "Select previous"),
    PAGE_DOWN("page_down", "Page down"),
    PAGE_UP("page_up", "Page up"),
    FIRST("first", "First item"),
    LAST("last", "Last item"),
    OPEN("open", "Open or play"),
    PARENT("parent", "Parent folder"),
    SHIFT_DOWN("shift_down", "Move queue item down / page down in library"),
    SHIFT_UP("shift_up", "Move queue item up / page up in library"),
}

data class KeyChord(val key: Key, val ctrl: Boolean = false, val alt: Boolean = false, val shift: Boolean = false)

enum class KeyPreset(val id: String, val bindings: Map<KeyAction, List<String>>) {
    DEFAULT(
        "default",
        mapOf(
            KeyAction.PAGE_DOWN to listOf("PageDown"),
            KeyAction.PAGE_UP to listOf("PageUp"),
            KeyAction.FIRST to listOf("Home"),
            KeyAction.LAST to listOf("End"),
        ),
    ),
    VIM(
        "vim",
        mapOf(
            KeyAction.SELECT_NEXT to listOf("j"),
            KeyAction.SELECT_PREVIOUS to listOf("k"),
            KeyAction.PAGE_DOWN to listOf("PageDown", "Ctrl+d"),
            KeyAction.PAGE_UP to listOf("PageUp", "Ctrl+u"),
            KeyAction.FIRST to listOf("Home", "g"),
            KeyAction.LAST to listOf("End", "G"),
            KeyAction.OPEN to listOf("l"),
            KeyAction.PARENT to listOf("h"),
            KeyAction.SHIFT_DOWN to listOf("J"),
            KeyAction.SHIFT_UP to listOf("K"),
        ),
    ),
}

private val letterKeys = listOf(
    Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
    Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
)

private val namedKeys = mapOf(
    "up" to Key.DirectionUp,
    "down" to Key.DirectionDown,
    "left" to Key.DirectionLeft,
    "right" to Key.DirectionRight,
    "pageup" to Key.PageUp,
    "pagedown" to Key.PageDown,
    "home" to Key.MoveHome,
    "end" to Key.MoveEnd,
    "enter" to Key.Enter,
    "backspace" to Key.Backspace,
)

/** Parses "j", "J" (Shift+j), "Ctrl+d" or "PageDown"; returns null for anything else. */
internal fun parseKeyChord(text: String): KeyChord? {
    val parts = text.trim().split('+')
    val modifiers = parts.dropLast(1).map { it.lowercase() }
    if (modifiers.any { it !in setOf("ctrl", "alt", "shift") }) return null
    val name = parts.last()
    val letter = name.singleOrNull()?.takeIf { it in 'a'..'z' || it in 'A'..'Z' }
    val key = if (letter != null) letterKeys[letter.lowercaseChar() - 'a'] else namedKeys[name.lowercase()] ?: return null
    return KeyChord(
        key,
        ctrl = "ctrl" in modifiers,
        alt = "alt" in modifiers,
        shift = "shift" in modifiers || letter?.isUpperCase() == true,
    )
}

data class KeyBindings(
    val preset: KeyPreset = KeyPreset.DEFAULT,
    val text: Map<KeyAction, List<String>> = preset.bindings,
    val problem: String? = null,
) {
    private val chords: Map<KeyChord, KeyAction> = buildMap {
        text.forEach { (action, specs) -> specs.forEach { spec -> parseKeyChord(spec)?.let { put(it, action) } } }
    }

    fun action(chord: KeyChord): KeyAction? = chords[chord]
}

/**
 * `keybindings.json` in the XDG config directory: `{"preset": "vim", "bindings": {"parent": ["h", "Backspace"]}}`.
 * Entries under `bindings` replace that action's preset keys; an empty list unbinds it.
 */
class KeyBindingsStore(val file: Path) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun load(): KeyBindings {
        if (!Files.exists(file)) return KeyBindings()
        return runCatching { parse(read()) }
            .getOrElse { KeyBindings(problem = "keybindings.json is not valid; using the default keys") }
    }

    /** Changes only the preset, keeping overrides. An unreadable file is left untouched. */
    fun selectPreset(preset: KeyPreset): KeyBindings {
        val document = runCatching { if (Files.exists(file)) read() else JsonObject() }
            .getOrElse { return load() }
        document.addProperty("preset", preset.id)
        return runCatching {
            Files.createDirectories(file.parent)
            val temporary = Files.createTempFile(file.parent, "keybindings", ".tmp")
            Files.writeString(temporary, gson.toJson(document) + "\n")
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            parse(document)
        }.getOrElse { load().copy(problem = "Could not save keybindings.json") }
    }

    private fun read(): JsonObject = JsonParser.parseString(Files.readString(file)).asJsonObject

    private fun parse(document: JsonObject): KeyBindings {
        val problems = mutableListOf<String>()
        val presetId = document.get("preset")?.asString ?: KeyPreset.DEFAULT.id
        val preset = KeyPreset.entries.firstOrNull { it.id == presetId }
            ?: KeyPreset.DEFAULT.also { problems += "unknown preset $presetId" }
        val merged = preset.bindings.toMutableMap()
        document.getAsJsonObject("bindings")?.entrySet()?.forEach { (id, value) ->
            val action = KeyAction.entries.firstOrNull { it.id == id }
            if (action == null) {
                problems += "unknown action $id"
                return@forEach
            }
            val specs = value.asJsonArray.map { it.asString }
            specs.filter { parseKeyChord(it) == null }.forEach { problems += "unknown key $it" }
            // A key the user assigns here no longer triggers its preset action.
            val taken = specs.mapNotNull(::parseKeyChord).toSet()
            merged.replaceAll { _, existing -> existing.filterNot { parseKeyChord(it) in taken } }
            merged[action] = specs
        }
        return KeyBindings(preset, merged, problems.takeIf { it.isNotEmpty() }?.joinToString(prefix = "keybindings.json: "))
    }
}
