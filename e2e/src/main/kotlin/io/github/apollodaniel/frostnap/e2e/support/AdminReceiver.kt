package io.github.apollodaniel.frostnap.e2e.support

import android.app.admin.DeviceAdminReceiver

/** Makes the app of the tests an administrator, so that random touches cannot freeze it. */
class AdminReceiver : DeviceAdminReceiver()
