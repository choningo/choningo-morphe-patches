package app.revanced.patches.kakaotalk.settings

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import app.morphe.patcher.util.getReference
import app.revanced.patches.kakaotalk.shared.Constants.COMPATIBILITY_KAKAOTALK
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

internal const val MORPHE_SETTINGS_CLASS = "Lapp/revanced/extension/kakaotalk/MorpheSettings;"
internal const val MORPHE_DIALOG_CLASS = "Lapp/revanced/extension/kakaotalk/MorpheSettingsDialog;"

internal object AppOnCreateFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "onCreate" && classDef.type == "Lcom/kakao/talk/application/App;"
    },
)

internal object AdaptiveSettingOnCreateFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
    custom = { method, classDef ->
        method.name == "onCreate" &&
            classDef.type == "Lcom/kakao/talk/activity/adaptive/setting/ui/AdaptiveSettingActivity;"
    },
)

internal object SettingPlainTextFingerprint : Fingerprint(
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
    filters = listOf(string("Plain(text=")),
    custom = { method, classDef ->
        method.name == "toString" && classDef.sourceFile == "SettingItemData.kt"
    },
)

internal object SettingMainActionHandlerFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
    custom = { method, classDef ->
        method.name == "invokeSuspend" &&
            classDef.sourceFile == "SettingMainScreenViewModel.kt" &&
            (method.implementation?.instructions?.count { it.opcode == Opcode.INSTANCE_OF } == 3)
    },
)

internal object SettingMainMapperLambdaFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    custom = { method, classDef ->
        method.name == "<clinit>" &&
            classDef.sourceFile == "SettingMainScreenViewModel.kt" &&
            classDef.interfaces.contains("Lkotlin/jvm/functions/Function4;")
    },
)

internal object SettingMainEmitFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Lkotlin/coroutines/Continuation;"),
    custom = { method, classDef ->
        method.name == "emit" &&
            classDef.sourceFile == "Emitters.kt" &&
            method.implementation?.instructions?.any { insn ->
                insn.opcode == Opcode.SGET_OBJECT &&
                    insn.getReference<FieldReference>()?.type?.endsWith("\$c;") == true &&
                    insn.getReference<FieldReference>()?.name == "C"
            } == true &&
            method.implementation?.instructions?.any { insn ->
                insn.opcode == Opcode.INVOKE_STATIC &&
                    insn.getReference<MethodReference>()?.let { ref ->
                        ref.returnType == "Ljava/util/ArrayList;" &&
                            ref.parameterTypes.size == 3 &&
                            ref.parameterTypes[0] == "Ljava/util/List;" &&
                            ref.parameterTypes[1] == "Lkotlin/jvm/functions/Function4;"
                    } == true
            } == true
    },
)

internal object SettingActivityBuildListFingerprint : Fingerprint(
    returnType = "Ljava/util/ArrayList;",
    filters = listOf(
        fieldAccess(name = "LABORATORY"),
        fieldAccess(name = "APPADMIN"),
    ),
    custom = { _, classDef ->
        classDef.sourceFile == "SettingActivity.kt"
    },
)

internal object MainSettingItemClickFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Landroid/content/Context;"),
    custom = { method, classDef ->
        classDef.sourceFile == "MainSettingItem.kt" && method.name == "e"
    },
)

@Suppress("unused")
val morpheSettingsPatch = patch(
    name = "Morphe Settings",
    description = "Adds a Morphe settings menu inside KakaoTalk Settings to view and toggle patches at runtime.",
) {
    compatibleWith(COMPATIBILITY_KAKAOTALK)
    extendWith("extensions/kakaotalk.mpe")

    execute {
        // 1. Initialize MorpheSettings with Application context in App.onCreate()
        AppOnCreateFingerprint.method.addInstructions(
            0,
            """
                invoke-static {p0}, $MORPHE_SETTINGS_CLASS->init(Landroid/content/Context;)V
            """.trimIndent(),
        )

        // 1b. Register AdaptiveSettingActivity reference (for opening native Morphe dialog on row tap)
        val adaptiveOnCreate = AdaptiveSettingOnCreateFingerprint.method
        val setContentIdx = adaptiveOnCreate.instructions.indexOfFirst { insn ->
            insn.opcode == Opcode.INVOKE_STATIC &&
                insn.getReference<MethodReference>()?.parameterTypes?.firstOrNull() ==
                "Landroidx/activity/ComponentActivity;"
        }
        if (setContentIdx == -1) {
            throw PatchException("Could not find ComponentActivity setContent call in AdaptiveSettingActivity.onCreate().")
        }
        adaptiveOnCreate.addInstructions(
            setContentIdx + 1,
            """
                invoke-static {p0}, $MORPHE_DIALOG_CLASS->registerActivity(Landroid/app/Activity;)V
            """.trimIndent(),
        )

        // 1c. Inject native "Morphe" row into AdaptiveSettingActivity's SettingMainScreen item list
        val plainTextClass = SettingPlainTextFingerprint.originalClassDef.type
        val emitMethod = SettingMainEmitFingerprint.method
        val emitInsns = emitMethod.instructions
        val checkCastListIdx = emitInsns.indexOfFirst { insn ->
            insn.opcode == Opcode.CHECK_CAST &&
                insn.getReference<TypeReference>()?.type == "Ljava/util/List;"
        }
        if (checkCastListIdx == -1) {
            throw PatchException("Could not find List check-cast in SettingMainScreen emitter.")
        }
        val emitListReg = (emitInsns[checkCastListIdx] as OneRegisterInstruction).registerA
        val sgetMapperInsn = emitInsns.getOrNull(checkCastListIdx + 1)
        if (sgetMapperInsn == null || sgetMapperInsn.opcode != Opcode.SGET_OBJECT) {
            throw PatchException("Could not find mapper SGET_OBJECT after List check-cast in SettingMainScreen emitter.")
        }
        val scratchReg = (sgetMapperInsn as OneRegisterInstruction).registerA
        emitMethod.addInstructions(
            checkCastListIdx + 1,
            """
                const-class v$scratchReg, $plainTextClass
                invoke-static {v$emitListReg, v$scratchReg}, $MORPHE_DIALOG_CLASS->appendNativeItem(Ljava/util/List;Ljava/lang/Class;)Ljava/util/List;
                move-result-object v$emitListReg
            """.trimIndent(),
        )

        // 1d. Intercept row click in SettingMainScreenViewModel action handler
        val actionMethod = SettingMainActionHandlerFingerprint.method
        val actionInsns = actionMethod.instructions
        val firstIgetItemIdx = actionInsns.indexOfFirst { insn ->
            insn.opcode == Opcode.IGET_OBJECT &&
                actionInsns.getOrNull(actionInsns.indexOf(insn) - 1)?.opcode == Opcode.CHECK_CAST
        }
        if (firstIgetItemIdx == -1) {
            throw PatchException("Could not find clicked SettingItem IGET_OBJECT in SettingMainScreenViewModel.")
        }
        val itemReg = (actionInsns[firstIgetItemIdx] as TwoRegisterInstruction).registerA
        val firstInstanceOfIdx = actionInsns.indexOfFirst { it.opcode == Opcode.INSTANCE_OF }
        val flagScratchReg = (actionInsns[firstInstanceOfIdx] as TwoRegisterInstruction).registerA
        actionMethod.addInstructions(
            firstIgetItemIdx + 1,
            """
                invoke-static {v$itemReg}, $MORPHE_DIALOG_CLASS->handleAdaptiveClick(Ljava/lang/Object;)Z
                move-result v$flagScratchReg
                if-eqz v$flagScratchReg, :not_morphe_adaptive_item
                sget-object v$flagScratchReg, Lkotlin/Unit;->a:Lkotlin/Unit;
                return-object v$flagScratchReg
                :not_morphe_adaptive_item
            """.trimIndent(),
        )

        // 2. Discover exact obfuscated types for MainSettingItem, MainSettingItemType, SettingItemModel
        val buildMethod = SettingActivityBuildListFingerprint.method
        val buildInsns = buildMethod.instructions

        val labFieldRef = buildInsns.firstNotNullOfOrNull { insn ->
            if (insn.opcode == Opcode.SGET_OBJECT) {
                insn.getReference<FieldReference>()?.takeIf { it.name == "LABORATORY" }
            } else {
                null
            }
        } ?: throw PatchException("Could not find LABORATORY enum field in SettingActivity.")

        val itemTypeEnumClass = labFieldRef.definingClass

        val mainSettingItemCtor = buildInsns.firstNotNullOfOrNull { insn ->
            if (insn.opcode == Opcode.INVOKE_DIRECT) {
                insn.getReference<MethodReference>()?.takeIf {
                    it.name == "<init>" &&
                        it.parameterTypes.size == 3 &&
                        it.parameterTypes[0] == itemTypeEnumClass &&
                        it.parameterTypes[2] == "I"
                }
            } else {
                null
            }
        } ?: throw PatchException("Could not find MainSettingItem.<init> in SettingActivity.")

        val mainSettingItemClass = mainSettingItemCtor.definingClass
        val modelClass = mainSettingItemCtor.parameterTypes[1].toString()

        val modelCtor = buildInsns.firstNotNullOfOrNull { insn ->
            if (insn.opcode == Opcode.INVOKE_DIRECT) {
                insn.getReference<MethodReference>()?.takeIf {
                    it.definingClass == modelClass &&
                        it.name == "<init>" &&
                        it.parameterTypes.size == 4 &&
                        it.parameterTypes[0] == "Ljava/lang/String;" &&
                        it.parameterTypes[1] == "Landroid/content/Intent;"
                }
            } else {
                null
            }
        } ?: throw PatchException("Could not find SettingItemModel.<init> in SettingActivity.")

        val p2Type = modelCtor.parameterTypes[2].toString()
        val p3Type = modelCtor.parameterTypes[3].toString()

        val returnIdx = buildInsns.indexOfLast { it.opcode == Opcode.RETURN_OBJECT }
        if (returnIdx == -1) {
            throw PatchException("Could not find RETURN_OBJECT in SettingActivity list builder.")
        }
        val listReg = (buildInsns[returnIdx] as OneRegisterInstruction).registerA

        // Append "Morphe" entry to the settings ArrayList right before returning it.
        buildMethod.addInstructions(
            returnIdx,
            """
                new-instance v0, $modelClass
                const-string v1, "Morphe"
                const/4 v2, 0x0
                invoke-direct {v0, v1, v2, v2, v2}, $modelClass-><init>(Ljava/lang/String;Landroid/content/Intent;$p2Type$p3Type)V
                new-instance v1, $mainSettingItemClass
                sget-object v2, $itemTypeEnumClass->LABORATORY:$itemTypeEnumClass
                const/16 v3, 0x8
                invoke-direct {v1, v2, v0, v3}, $mainSettingItemClass-><init>($itemTypeEnumClass$modelClass${"I"})V
                invoke-virtual {v$listReg, v1}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z
            """.trimIndent(),
        )

        // 3. Intercept click in MainSettingItem.e(Context) when title == "Morphe"
        val clickMethod = MainSettingItemClickFingerprint.method
        val modelFieldRef = clickMethod.instructions.firstNotNullOfOrNull { insn ->
            if (insn.opcode == Opcode.IGET_OBJECT) {
                insn.getReference<FieldReference>()?.takeIf { it.type == modelClass }
            } else {
                null
            }
        } ?: throw PatchException("Could not find model field in MainSettingItem.e().")

        clickMethod.addInstructions(
            0,
            """
                iget-object v0, p0, $mainSettingItemClass->${modelFieldRef.name}:$modelClass
                iget-object v0, v0, $modelClass->a:Ljava/lang/String;
                invoke-static {p1, v0}, $MORPHE_DIALOG_CLASS->handleClick(Landroid/content/Context;Ljava/lang/String;)Z
                move-result v0
                if-eqz v0, :not_morphe_item
                return-void
                :not_morphe_item
            """.trimIndent(),
        )
    }
}
