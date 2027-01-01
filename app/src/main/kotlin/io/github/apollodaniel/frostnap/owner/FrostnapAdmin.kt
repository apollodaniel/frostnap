package io.github.apollodaniel.frostnap.owner

import android.app.admin.DeviceAdminReceiver

/** Lets a person make Frostnap the device owner with one command. It asks for no policy, because the owner needs none to freeze. */
class FrostnapAdmin : DeviceAdminReceiver()
