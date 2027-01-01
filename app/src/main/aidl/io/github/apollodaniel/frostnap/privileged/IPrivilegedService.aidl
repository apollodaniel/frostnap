package io.github.apollodaniel.frostnap.privileged;

/** What the app asks from its own process that runs with the access of Shizuku. */
interface IPrivilegedService {
    /** Shizuku calls it to end the process. The number is part of its protocol. */
    void destroy() = 16777114;

    /** The Linux user the process runs as: 2000 for ADB, 0 for root. */
    int uid() = 1;

    /** Ends the process when the app that made this ends. Shizuku does it too, but not when it stopped before the app. */
    void endWith(IBinder life) = 13;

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

    /** The apps on the screen, or that were on it when it turned off, and the ones that play audio, with the name of a SkipReason. */
    Map<String, String> inUse() = 7;

    /** The name that Android gives to the state of deep Doze. */
    String dozeState() = 8;

    /** Enters deep Doze, and leaves nothing forced. Returns the state after it. */
    String enterDoze() = 9;

    /** Ends Doze. Returns the state after it. */
    String leaveDoze() = 10;

    /** When Android began to remember the use of the apps, and then the last use of each one, or 0. In milliseconds. */
    long[] lastUses(in String[] packageNames) = 15;

    /** Hides the apps, which only root can do. Returns the code of a FreezeResult for each one. */
    int[] hide(in String[] packageNames) = 30;

    /** Undoes hide. */
    int[] unhide(in String[] packageNames) = 31;

    /** What can turn off with the screen, by the id of a Switch: 1 when it is on, 0 when it is off, -1 when the phone does not have it. */
    int switchState(String id) = 11;

    /** Changes it, waits for the change for at most this long, and returns the state after it. */
    int setSwitch(String id, boolean on, int limitMs) = 12;

    /** The apps that escape Doze: the package name, and the name of its Exemption. */
    Map<String, String> dozeExemptions() = 41;

    /** Puts one app in that list or takes it out. Returns the list after it. */
    Map<String, String> setDozeExemption(String packageName, boolean exempt) = 42;

    /** What Android restricts in each app because it distracts, as the numbers of Distractions. */
    int[] distractions(in String[] packageNames) = 43;

    /** Hides the notifications of the apps, and keeps their other restrictions. Returns the numbers after it. */
    int[] hideNotifications(in String[] packageNames) = 44;

    /** Undoes it, with the numbers of before. It changes only the apps that are still hidden. Returns the numbers after it. */
    int[] showNotifications(in String[] packageNames, in int[] before) = 45;
}
