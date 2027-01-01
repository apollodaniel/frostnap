package io.github.apollodaniel.frostnap.privileged;

/** What the app asks from its own process that runs with the access of Shizuku. */
interface IPrivilegedService {
    /** Shizuku calls it to end the process. The number is part of its protocol. */
    void destroy() = 16777114;

    /** The Linux user the process runs as: 2000 for ADB, 0 for root. */
    int uid() = 1;

    /** Every installed app that is never frozen: the package name, and the name of its Protection. */
    Map<String, String> protectedApps() = 2;

    /** What freezing will change, as it is now: the background mode and the enabled state of each app, one after the other. */
    int[] before(in String[] packageNames) = 3;

    /** Suspends the apps, or disables them. Returns the code of a FreezeResult for each one. */
    int[] freeze(in String[] packageNames, boolean disable) = 4;

    /** Undoes freeze, with the numbers that before returned. It changes only what is still as freeze left it. */
    int[] unfreeze(in String[] packageNames, boolean disabled, in int[] before) = 5;

    /** Clears the mark that makes Android refuse to suspend the app. Returns the code of a FreezeResult. */
    int clearExemption(String packageName) = 6;
}
