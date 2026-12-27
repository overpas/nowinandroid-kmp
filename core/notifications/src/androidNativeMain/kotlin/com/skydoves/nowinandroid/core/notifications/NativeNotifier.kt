/*
 * Designed and developed by 2026 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package com.skydoves.nowinandroid.core.notifications

import androidx.compose.ui.internal.AndroidJni
import com.skydoves.nowinandroid.core.model.data.NewsResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import platform.android.jobject

private const val CHANNEL = "news"
private const val BUILDER = "android/app/Notification\$Builder"

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class NativeNotifier : Notifier {
    override fun postNewsNotifications(newsResources: List<NewsResource>) {
        if (newsResources.isEmpty()) return
        AndroidJni.withEnv {
            if (AndroidJni.sdkVersion >= 33 &&
                int(
                    application,
                    "checkSelfPermission",
                    "(Ljava/lang/String;)I",
                    "android.permission.POST_NOTIFICATIONS",
                ) !=
                0
            ) {
                return@withEnv
            }
            val manager =
                call(application, "getSystemService", "(Ljava/lang/String;)Ljava/lang/Object;", "notification")
            if (AndroidJni.sdkVersion >= 26) {
                val channel = construct(
                    "android/app/NotificationChannel",
                    "(Ljava/lang/String;Ljava/lang/CharSequence;I)V",
                    CHANNEL,
                    NEWS_NOTIFICATION_CHANNEL_NAME,
                    3,
                )
                void(channel, "setDescription", "(Ljava/lang/String;)V", NEWS_NOTIFICATION_CHANNEL_DESCRIPTION)
                void(manager, "createNotificationChannel", "(Landroid/app/NotificationChannel;)V", channel)
            }
            val resources = call(application, "getResources", "()Landroid/content/res/Resources;")
            val icon = int(
                resources,
                "getIdentifier",
                "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)I",
                "core_notifications_ic_nia_notification",
                "drawable",
                text(application, "getPackageName"),
            )
            val items = newsResources.take(MAX_NUM_NOTIFICATIONS)
            for (item in items) {
                AndroidJni.withEnv { notify(manager, icon, item.title, item) }
            }
            notify(manager, icon, newsNotificationGroupSummary(items.size), null)
        }
    }

    private fun AndroidJni.notify(manager: jobject?, icon: Int, title: String, news: NewsResource?) {
        val builder = if (AndroidJni.sdkVersion >= 26) {
            construct(BUILDER, "(Landroid/content/Context;Ljava/lang/String;)V", application, CHANNEL)
        } else {
            construct(BUILDER, "(Landroid/content/Context;)V", application)
        }
        call(builder, "setSmallIcon", "(I)L$BUILDER;", icon)
        call(builder, "setContentTitle", "(Ljava/lang/CharSequence;)L$BUILDER;", title)
        call(builder, "setGroup", "(Ljava/lang/String;)L$BUILDER;", "NEWS_NOTIFICATIONS")
        call(builder, "setGroupSummary", "(Z)L$BUILDER;", news == null)
        call(builder, "setAutoCancel", "(Z)L$BUILDER;", true)
        if (news != null) {
            val uri = static("android/net/Uri", "parse", "(Ljava/lang/String;)Landroid/net/Uri;", news.newsDeepLink())
            val intent = construct(
                "android/content/Intent",
                "(Ljava/lang/String;Landroid/net/Uri;)V",
                "android.intent.action.VIEW",
                uri,
            )
            call(
                intent,
                "setPackage",
                "(Ljava/lang/String;)Landroid/content/Intent;",
                text(application, "getPackageName"),
            )
            val pending = static(
                "android/app/PendingIntent",
                "getActivity",
                "(Landroid/content/Context;ILandroid/content/Intent;I)Landroid/app/PendingIntent;",
                application,
                0,
                intent,
                0x0c000000, // FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE
            )
            call(builder, "setContentIntent", "(Landroid/app/PendingIntent;)L$BUILDER;", pending)
            call(builder, "setContentText", "(Ljava/lang/CharSequence;)L$BUILDER;", news.content)
        }
        val notification = call(builder, "build", "()Landroid/app/Notification;")
        void(manager, "notify", "(ILandroid/app/Notification;)V", news?.id?.hashCode() ?: 1, notification)
    }
}
