package com.voidturbo.v3;

interface IShellService {
    void destroy() = 16777114;
    String execCommand(String command) = 1;
    int execExitCode(String command) = 2;
}
