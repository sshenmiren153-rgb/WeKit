package dev.ujhhgtg.wekit.features.api.core

import android.util.Pair
import dev.ujhhgtg.wekit.R
import dev.ujhhgtg.wekit.dexkit.abc.IResolveDex
import dev.ujhhgtg.wekit.dexkit.dsl.dexMethod
import dev.ujhhgtg.wekit.features.core.ApiFeature
import dev.ujhhgtg.wekit.features.core.FeatureCategoryIds
import dev.ujhhgtg.wekit.utils.WeLogger
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Modifier

object WeAppMsgApi : ApiFeature(), IResolveDex {

    override val technicalId = "AppMsg 发送服务"
    override val nameRes = R.string.feature_we_app_msg_api_name
    override val categoryIds = listOf(FeatureCategoryIds.API)
    override val descriptionRes = R.string.feature_we_app_msg_api_description

    data class NativeSendResult(val statusCode: Int, val localMsgId: Long?)

    private val methodParseXml by dexMethod()    // op0.q.u(String)
    private val methodSendAppMsg by dexMethod()  // k0.J(...)

    private const val TAG = "WeAppMsgApi"

    override fun resolveDex(dexKit: DexKitBridge) {
        // Ported from WCX (GPL-3.0): since 8.0.80 "parse msg failed" /
        // "parse amessage xml failed" are referenced by 3-4 classes, so
        // finding AppMsgContent by those strings multi-hits and .single()
        // throws. Reverse-derive from structure instead: the one AppMsgLogic
        // method referencing "isUseOriginThumb:%b" takes AppMsgContent as
        // its first parameter, which yields both class names uniquely.
        // The old string-based lookup stays as fallback for builds where
        // that log string is absent.
        val sendWithThumb = dexKit.findMethod {
            matcher {
                usingStrings("isUseOriginThumb:%b")
            }
        }.firstOrNull()

        val contentClassName: String
        val logicClassName: String
        if (sendWithThumb != null &&
            !sendWithThumb.paramTypeNames.firstOrNull().isNullOrBlank() &&
            sendWithThumb.declaredClassName.isNotBlank()
        ) {
            contentClassName = sendWithThumb.paramTypeNames.first()
            logicClassName = sendWithThumb.declaredClassName
        } else {
            contentClassName = dexKit.findClass {
                matcher {
                    usingStrings("<appmsg appid=\"", "parse amessage xml failed")
                }
            }.single().name
            logicClassName = dexKit.findClass {
                matcher {
                    usingStrings("MicroMsg.AppMsgLogic", "summerbig sendAppMsg attachFilePath")
                }
            }.single().name
        }
        WeLogger.i(TAG, "AppMsgContent=$contentClassName, AppMsgLogic=$logicClassName")

        methodParseXml.find(dexKit, true) {
            matcher {
                declaredClass = contentClassName
                modifiers = Modifier.PUBLIC or Modifier.STATIC
                paramTypes(String::class.java.name)
                returnType = contentClassName
                usingStrings("parse msg failed")
            }
        }

        // Send: AppMsgLogic's 6-arg overload
        // (AppMsgContent, String, String, String, String, byte[]) -> Pair.
        // WCX verified this overload on 8.0.80; several 6-arg methods exist
        // in the class, so narrow by first-parameter type + Pair return.
        // (A 13-arg overload is mentioned in WCX comments for another call
        // path, but its signature is not recorded anywhere we can verify,
        // so it is deliberately not guessed here; sendXmlAppMsg guards the
        // resolved arity before invoking.)
        methodSendAppMsg.find(dexKit) {
            matcher {
                declaredClass = logicClassName
                modifiers = Modifier.STATIC
                paramCount = 6
                paramTypes(
                    contentClassName,
                    "java.lang.String",
                    null,
                    null,
                    null,
                    null
                )
                returnType = "android.util.Pair"
            }
        }
    }

    fun sendXmlAppMsg(
        target: String,
        title: String,
        appId: String,
        url: String?,
        data: ByteArray?,
        xmlContent: String
    ): Boolean {
        return try {
            if (methodSendAppMsg.method.parameterCount != 6) {
                WeLogger.e(
                    TAG,
                    "unexpected AppMsgLogic send arity: ${methodSendAppMsg.method.parameterCount}"
                )
                return false
            }
            WeLogger.i(TAG, "sending appmsg to $target")
            val contentObj = methodParseXml.method.invoke(null, xmlContent)
            if (contentObj == null) {
                WeLogger.e(TAG, "failed to parse xml")
                return false
            }

            methodSendAppMsg.method.invoke(
                null,         // static
                contentObj, // content
                appId,             // appId
                title,             // title/appName
                target,            // toUser
                url,               // url
                data               // thumbDat
            )

            true
        } catch (e: Throwable) {
            WeLogger.e(TAG, "failed to send appmsg", e)
            false
        }
    }

    fun sendAppMsgObject(target: String, contentObj: Any): NativeSendResult {
        val result = methodSendAppMsg.method.invoke(
            null,
            contentObj,
            "",
            "",
            target,
            "",
            null,
        ) as Pair<*, *>
        return NativeSendResult(result.first as Int, result.second as? Long)
    }
}
