package dev.ujhhgtg.wekit.features.items.system

import android.content.Context
import android.view.View
import android.widget.Button
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.core.view.isGone
import androidx.core.view.isVisible
import dev.ujhhgtg.wekit.R
import dev.ujhhgtg.wekit.dexkit.abc.IResolveDex
import dev.ujhhgtg.wekit.dexkit.dsl.dexMethod
import dev.ujhhgtg.wekit.features.core.FeatureCategoryIds
import dev.ujhhgtg.wekit.features.core.SwitchFeature
import dev.ujhhgtg.wekit.ui.content.AlertDialogContent
import dev.ujhhgtg.wekit.ui.content.Button
import dev.ujhhgtg.wekit.ui.content.TextButton
import dev.ujhhgtg.wekit.ui.utils.showComposeDialog
import dev.ujhhgtg.wekit.utils.WeLogger
import org.luckypray.dexkit.DexKitBridge

object ForceTabletMode : SwitchFeature(), IResolveDex {

    override val technicalId = "强制平板模式"
    override val nameRes = R.string.feature_force_tablet_mode_name
    override val categoryIds = listOf(FeatureCategoryIds.SYSTEM_PRIVACY)
    override val descriptionRes = R.string.feature_force_tablet_mode_description

    private val methodIsTablet by dexMethod()
//    private val methodIsTablet2 by dexMethod {
//        matcher {
//            usingEqStrings("MicroMsg.UIUtils", "isRoyoleFoldableDevice!!!")
//        }
//    }
    // 8.0.81: the bare string now hits 4 methods (3 initView/onCreate plus
    // the real binder). The 8078 target shape is (View, LifecycleOwner)->void,
    // so pin first param View + 2 params + void to converge back to one.
    // allowFailure + guard: button reveal is best-effort, isTablet is core.
    private val methodOtherDeviceLoginButtonIsVisible by dexMethod(allowFailure = true) {
        matcher {
            usingEqStrings("loginAsOtherDeviceBtn")
            paramTypes("android.view.View", null)
            returnType(Void.TYPE)
        }
    }
//    private val methodCgiCheckLoginAsPad by dexMethod {
//        matcher {
//            usingEqStrings("MicroMsg.CgiCheckLoginAsPad", "/cgi-bin/micromsg-bin/checkloginaspad")
//        }
//    }

    override fun resolveDex(dexKit: DexKitBridge) {
        val modernTabletMethods = dexKit.findMethod {
            matcher {
                returnType = "boolean"
                usingEqStrings(
                    "MicroMsg.UIUtils",
                    "inTabletEnv, no tablet condition matched, return false",
                )
            }
        }

        when (modernTabletMethods.size) {
            1 -> methodIsTablet.setDescriptor(modernTabletMethods.single())
            // "eebbk" is an orphan string on 8.0.79+ (batch-1 list #31, WCX
            // ForceTabletMode GPL-3.0): single model string + boolean return,
            // allowFailure so a miss degrades instead of failing the feature.
            0 -> methodIsTablet.find(dexKit, allowFailure = true) {
                matcher {
                    returnType = "boolean"
                    usingEqStrings("Lenovo TB-9707F")
                }
            }

            else -> error(
                "multiple modern tablet environment methods found: " +
                    modernTabletMethods.joinToString { it.descriptor }
            )
        }
    }

    override fun onEnable() {
        if (methodIsTablet.isPlaceholder) {
            WeLogger.w("ForceTabletMode", "isTablet anchor not found, tablet spoof skipped")
        } else methodIsTablet.hookAfter {
            result = !Throwable().stackTraceToString().contains("com.tencent.mm.pluginsdk.ui.chat")
        }

//        methodIsTablet2.hookBefore {
//            result = true
//        }

        // 8.0.80+ passes the page root View, not the Button itself (WCX
        // ForceTabletMode, GPL-3.0): after the binder runs, find the button
        // by resource name inside the root and force it visible. On 8.0.78
        // args[0] may be the button directly, handled by the id check too.
        if (methodOtherDeviceLoginButtonIsVisible.isPlaceholder) {
            WeLogger.w("ForceTabletMode", "loginAsOtherDeviceBtn anchor not found, reveal skipped")
        } else methodOtherDeviceLoginButtonIsVisible.hookAfter {
            val root = args.firstOrNull { it is View } as? View ?: return@hookAfter
            revealOtherDeviceLoginButton(root)
        }

//        "com.tencent.mm.plugin.account.ui.LoginHistoryUI".toClass().reflekt().firstMethod("initView").hookAfter {
//            val btn = thisObject!!.reflekt().firstField {
//                type = Button::class
//            }.get()!! as Button
//            btn.isVisible = true
//        }

//        methodCgiCheckLoginAsPad.hookBefore {
//            result = true
//        }
    }

    private fun revealOtherDeviceLoginButton(root: View) {
        val res = root.context.resources
        val id = runCatching {
            res.getIdentifier("loginAsOtherDeviceBtn", "id", root.context.packageName)
        }.getOrDefault(0)
        val button = when {
            id != 0 && root.id == id -> root
            id != 0 -> root.findViewById<View>(id)
            root is Button -> root
            else -> null
        } ?: return
        if (button.isGone) button.isVisible = true
    }

    override fun onBeforeToggle(newState: Boolean, context: Context): Boolean {
        if (newState) {
            showComposeDialog(context) {
                AlertDialogContent(
                    title = { Text(text = stringResource(R.string.warning)) },
                    text = { Text(text = stringResource(R.string.system_risky_feature_warning)) },
                    confirmButton = {
                        Button(onClick = {
                            applyToggle(true)
                            onDismiss()
                        }) {
                            Text(stringResource(R.string.dialog_confirm))
                        }
                    },
                    dismissButton = {
                        TextButton(onDismiss) {
                            Text(stringResource(R.string.dialog_cancel))
                        }
                    }
                )
            }
            return false
        }

        return true
    }
}
