package app.revanced.patches.kakaotalk.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

internal object MainTabEnumFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.STATIC, AccessFlags.CONSTRUCTOR),
    returnType = "V",
    custom = { _, classDef ->
        classDef.sourceFile == "MainTab.kt" &&
            classDef.staticFields.any { it.name == "Shopping" }
    },
)

internal object MainTabConfigResolveFingerprint : Fingerprint(
    filters = listOf(
        app.morphe.patcher.fieldAccess(name = "Shopping"),
    ),
    custom = { method, classDef ->
        classDef.sourceFile == "MainTabConfig.kt" &&
            method.parameterTypes.size == 2 &&
            method.parameterTypes[0].toString() == "I"
    },
)

@Suppress("unused")
val removeShopTabPatch = patch(
    name = "Remove shop tab",
    description = "Disables the Shopping tab from the bottom navigation bar in KakaoTalk 26.x.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)

    execute {
        val mainTabClass = MainTabEnumFingerprint.originalClassDef.type
        val method = MainTabConfigResolveFingerprint.method
        val insns = method.instructions

        // In MainTabConfig.a(int, Config):
        //   iget-boolean v2, v3, Config->f:Z
        //   if-eqz v2, :not_shopping
        //   sget-object v2, MainTab->Shopping:MainTab
        //   return-object v2
        val shopIdx = insns.indexOfFirst { insn ->
            insn.opcode == Opcode.SGET_OBJECT &&
                insn.getReference<FieldReference>()?.let {
                    it.definingClass == mainTabClass && it.name == "Shopping"
                } == true
        }
        if (shopIdx <= 0) {
            throw PatchException("Could not find MainTab.Shopping reference in MainTabConfig.")
        }

        val ifEqz = insns[shopIdx - 1]
        if (ifEqz.opcode != Opcode.IF_EQZ) {
            throw PatchException("Expected IF_EQZ right before MainTab.Shopping in MainTabConfig.")
        }

        val reg = (ifEqz as OneRegisterInstruction).registerA
        method.addInstruction(
            shopIdx - 1,
            BuilderInstruction11n(Opcode.CONST_4, reg, 0x0),
        )
    }
}
