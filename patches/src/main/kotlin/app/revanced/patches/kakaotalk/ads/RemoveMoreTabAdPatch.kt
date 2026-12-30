package app.revanced.patches.kakaotalk.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal object AdBigUiModelFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(
        string("AdBig(uiModel="),
    ),
    custom = { method, classDef ->
        method.name == "toString" && classDef.sourceFile == "MoreTabItem.kt"
    },
)

internal object MoreTabViewModelListBuilderFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
    filters = listOf(
        methodCall(definingClass = "Lkotlin/collections/a;", name = "createListBuilder"),
    ),
    custom = { method, classDef ->
        method.name == "invokeSuspend" && classDef.sourceFile == "MoreTabViewModel.kt"
    },
)

@Suppress("unused")
val removeMoreTabAdPatch = patch(
    name = "Remove More tab ad",
    description = "Removes the AdBig banner card from the More tab UI.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val adBigClass = AdBigUiModelFingerprint.originalClassDef.type
        val method = MoreTabViewModelListBuilderFingerprint.method
        val insns = method.instructions

        val addIndices = insns.mapIndexedNotNull { idx, insn ->
            if (insn.opcode == Opcode.INVOKE_INTERFACE &&
                insn.getReference<MethodReference>()?.name == "add"
            ) {
                val prev = insns.getOrNull(idx - 1)
                val prevRef = prev?.getReference<MethodReference>()
                if (prev?.opcode == Opcode.INVOKE_DIRECT &&
                    prevRef?.definingClass == adBigClass &&
                    prevRef.name == "<init>"
                ) {
                    idx
                } else {
                    null
                }
            } else {
                null
            }
        }

        if (addIndices.isEmpty()) {
            throw PatchException("Could not find AdBig List.add() call in MoreTabViewModel.")
        }

        // Replace List.add(AdBig) with nop so the AdBig item is never added to the More tab list.
        addIndices.forEach { idx ->
            method.replaceInstruction(idx, "nop")
        }
    }
}
