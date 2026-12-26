package dev.ujhhgtg.wekit.features.items.system

import dev.ujhhgtg.wekit.R
import dev.ujhhgtg.wekit.dexkit.abc.IResolveDex
import dev.ujhhgtg.wekit.dexkit.dsl.dexMethod
import dev.ujhhgtg.wekit.features.core.FeatureCategoryIds
import dev.ujhhgtg.wekit.features.core.SwitchFeature

object DisableShareScreenshotToast : SwitchFeature(), IResolveDex {

    override val technicalId = "禁用「转发截图」提示"
    override val nameRes = R.string.feature_disable_share_screenshot_toast_name
    override val categoryIds = listOf(FeatureCategoryIds.SYSTEM_PRIVACY)
    override val descriptionRes = R.string.feature_disable_share_screenshot_toast_description

    // Dual-anchor port from WCX DisableShareScreenshotToast (GPL-3.0):
    // 8.0.80+ deleted the showShareTongue string and moved the share UI to a
    // BottomSheet whose entry is initImageBottomSheet (boolean return);
    // the legacy anchor is kept for 8.0.78. Each is allowFailure and only
    // the resolved one is hooked, so both versions degrade to one hook.
    private val methodDisplayToast by dexMethod(allowFailure = true) {
        searchPackages("com.tencent.mm.ui.feature.api.screenshot")
        matcher {
            usingEqStrings("MicroMsg.ScreenShotShareService", "initImageBottomSheet, getTopActivity failed")
        }
    }

    private val methodDisplayToastLegacy by dexMethod(allowFailure = true) {
        searchPackages("com.tencent.mm.ui.feature.api.screenshot")
        matcher {
            usingEqStrings("MicroMsg.ScreenShotShareService", "showShareTongue, shareTongue already showing, reset onClick & countDown")
        }
    }

    override fun onEnable() {
        listOf(methodDisplayToast, methodDisplayToastLegacy)
            .filter { !it.isPlaceholder }
            .forEach { delegate ->
                delegate.hookBefore {
                    // New entry returns boolean (false blocks the sheet),
                    // legacy entry is void; match the resolved method.
                    result = if (delegate.method.returnType == Boolean::class.javaPrimitiveType) {
                        false
                    } else {
                        null
                    }
                }
            }
    }
}
