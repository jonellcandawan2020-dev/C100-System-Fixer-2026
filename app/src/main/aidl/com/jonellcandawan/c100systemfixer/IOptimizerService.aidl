package com.jonellcandawan.c100systemfixer;

interface IOptimizerService {
    String forceStopApps(in String[] packages) = 1;
    void destroy() = 16777114;
}
