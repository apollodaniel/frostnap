package io.github.apollodaniel.frostnap.core.access

/** How the phone answered when Frostnap asked for root. */
enum class SuAnswer {
    /** Not asked yet, or still waiting for the person. */
    NONE,
    ALLOWED,
    REFUSED,

    /** There is no `su` that Frostnap can see. Some root managers hide it from the apps that they did not allow. */
    MISSING
}

/** A connection that works is worth more than the last answer: root may have been given and taken since then. */
fun rootState(answer: SuAnswer, service: ServiceLink): AccessState = when {
    service is ServiceLink.Connected -> if (Privilege.ofUid(service.uid) ==
        Privilege.ROOT
    ) {
        AccessState.Ready(Privilege.ROOT)
    } else {
        AccessState.Failed
    }

    answer == SuAnswer.MISSING -> AccessState.NotInstalled

    answer == SuAnswer.REFUSED -> AccessState.Blocked

    service == ServiceLink.Failed -> AccessState.Failed

    else -> AccessState.Connecting
}

/** What goes into the shell of `su`. It has nothing but names that Android gave, and each one is checked. */
object RootCommand {
    /** Letters, digits and what Android puts in the folder of an app. Nothing here means anything to a shell. */
    private val path = Regex("(/[A-Za-z0-9._~=+-]+)+\\.apk")
    private val name = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    private const val ROOT = "0"

    /**
     * First it says who the shell runs as, which tells a refusal from a service that did not start. Then it leaves the
     * service on its own, so that the shell can end.
     */
    fun start(apk: String, packageName: String, mainClass: String): String {
        require(path.matches(apk)) { "Not the path of an app: $apk" }
        require(name.matches(packageName) && name.matches(mainClass)) { "Not names: $packageName, $mainClass" }
        return "id -u; CLASSPATH=$apk /system/bin/app_process /system/bin --nice-name=$packageName:privileged $mainClass" +
            " </dev/null >/dev/null 2>&1 &"
    }

    /** [output] has what the shell wrote, and some root managers write a line of their own before. */
    fun answer(output: String): SuAnswer = if (output.lineSequence().any { it.trim() == ROOT }) SuAnswer.ALLOWED else SuAnswer.REFUSED
}
