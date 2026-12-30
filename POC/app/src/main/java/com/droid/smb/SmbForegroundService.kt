/*
 * DroidSMB - SMB server for Android
 * Copyright (C) 2026  DroidSMB contributors
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, see <https://www.gnu.org/licenses/old-licenses/gpl-2.0.html>
 */
package com.droid.smb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * POC 前台服务：为将来"离开 Activity 后仍持续运行 smbd"预留。
 * 第一版仅展示通知，实际 smbd 由 EngineController 在 ViewModel 生命周期内驱动。
 */
class SmbForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "smb_poc"
        const val NOTIF_ID = 1001
    }

    override fun onCreate() {
        super.onCreate()
        LogHub.i(this, LogHub.Module.APP, "SVC_CREATE", "foreground service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "DroidSMB", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif: Notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("DroidSMB")
            .setContentText("SMB 服务运行中")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .build()
        startForeground(NOTIF_ID, notif)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        LogHub.i(this, LogHub.Module.APP, "SVC_DESTROY", "foreground service destroyed")
        super.onDestroy()
    }
}