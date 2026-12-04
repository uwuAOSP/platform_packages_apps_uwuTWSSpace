/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.twsspace

import android.app.Application
import org.uwuaosp.twsspace.bluetooth.TwsDeviceManager

class TwsSpaceApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TwsDeviceManager.init(this)
    }
}
