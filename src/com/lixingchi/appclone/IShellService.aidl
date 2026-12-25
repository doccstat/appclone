package com.lixingchi.appclone;

interface IShellService {
    void destroy() = 16777114;
    String[] run(String command, long timeoutMillis) = 1;
    int getUid() = 2;
}
