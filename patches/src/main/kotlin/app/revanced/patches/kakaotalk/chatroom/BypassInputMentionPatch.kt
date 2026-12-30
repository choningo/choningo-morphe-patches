package app.revanced.patches.kakaotalk.chatroom

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

internal object InputComponentInitFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    custom = { method, classDef ->
        classDef.sourceFile == "InputComponent.kt" &&
            !classDef.type.contains("$") &&
            method.parameterTypes.size >= 6
    },
)

internal object MentionComponentClassFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    custom = { method, classDef ->
        classDef.sourceFile == "MentionComponent.kt" && method.parameterTypes.size >= 8
    },
)

@Suppress("unused")
val bypassInputMentionPatch = patch(
    name = "Bypass input mention limit in non-multichat",
    description = "Allows initializing the mention component in non-multichat rooms.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val mentionComponentType = MentionComponentClassFingerprint.originalClassDef.type
        val method = InputComponentInitFingerprint.method
        val insns = method.instructions

        val newInstanceIdx = insns.indexOfFirst { insn ->
            insn.opcode == Opcode.NEW_INSTANCE &&
                insn.getReference<TypeReference>()?.type == mentionComponentType
        }
        if (newInstanceIdx > 0 && insns[newInstanceIdx - 1].opcode.name.startsWith("IF_")) {
            method.replaceInstruction(newInstanceIdx - 1, "nop")
        }
    }
}
