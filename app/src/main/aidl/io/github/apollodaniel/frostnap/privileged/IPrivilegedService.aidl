package io.github.apollodaniel.frostnap.privileged;

/** What the app asks from its own process that runs with the access of Shizuku. */
interface IPrivilegedService {
    /** Shizuku calls it to end the process. The number is part of its protocol. */
    void destroy() = 16777114;

    /** The Linux user the process runs as: 2000 for ADB, 0 for root. */
    int uid() = 1;
}
