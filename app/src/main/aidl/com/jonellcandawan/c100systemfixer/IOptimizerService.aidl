package com.jonellcandawan.c100systemfixer;

interface IOptimizerService {
    String forceStopApps(in String[] packages);
    void destroy() = 16777114;
}
