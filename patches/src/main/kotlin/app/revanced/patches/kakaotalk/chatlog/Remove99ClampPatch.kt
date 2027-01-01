package app.revanced.patches.kakaotalk.chatlog

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22t

internal object ProcessWatermarkCountFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf(),
    filters = listOf(
        string("notiRead"),
        string("openlinkSettingShowUnreadCount"),
    ),
)

@Suppress("unused")
val remove99ClampPatch = patch(
    name = "Disable 99 unread limit",
    description = "Skip the 99-cap so unread count shows the full value.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val method = ProcessWatermarkCountFingerprint.method
        val ifLeInsns = method.instructions
            .filterIsInstance<BuilderInstruction22t>()
            .filter { it.opcode == Opcode.IF_LE }

        if (ifLeInsns.isEmpty()) {
            throw PatchException("Could not find IF_LE 99-clamp instruction.")
        }

        ifLeInsns.forEach { ifle ->
            val idx = method.instructions.indexOf(ifle)
            method.replaceInstruction(idx, BuilderInstruction10t(Opcode.GOTO, ifle.target))
        }
    }
}
