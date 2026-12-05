package com.jonellcandawan.c100systemfixer;

import android.os.RemoteException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class OptimizerUserService extends IOptimizerService.Stub {
    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
        "com.facebook.katana",
        "com.google.android.youtube",
        "com.facebook.orca",
        "com.instagram.android",
        "com.zhiliaoapp.musically",
        "com.android.chrome"
    ));

    public OptimizerUserService() {}

    @Override
    public String forceStopApps(String[] packages) throws RemoteException {
        StringBuilder result = new StringBuilder();
        if (packages == null) return "FAILED|No app list received";
        for (String pkg : packages) {
            if (pkg == null || !ALLOWED.contains(pkg)) continue;
            try {
                Process check = new ProcessBuilder("/system/bin/pm", "path", pkg)
                    .redirectErrorStream(true).start();
                String pathOutput;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(check.getInputStream()))) {
                    StringBuilder output = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) output.append(line).append('\n');
                    pathOutput = output.toString();
                }
                int checkCode = check.waitFor();
                if (checkCode != 0 || !pathOutput.contains("package:")) {
                    result.append("NOT_INSTALLED|").append(pkg).append('\n');
                    continue;
                }
                Process stop = new ProcessBuilder("/system/bin/am", "force-stop", pkg)
                    .redirectErrorStream(true).start();
                String stopOutput;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stop.getInputStream()))) {
                    StringBuilder output = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) output.append(line).append(' ');
                    stopOutput = output.toString().trim();
                }
                int exit = stop.waitFor();
                if (exit == 0) result.append("SUCCESS|").append(pkg).append("|force-stop command completed");
                else result.append("FAILED|").append(pkg).append("|exit=").append(exit).append(" ").append(stopOutput);
                result.append('\n');
            } catch (Exception e) {
                result.append("FAILED|").append(pkg).append("|").append(e.getClass().getSimpleName()).append(": ").append(e.getMessage()).append('\n');
            }
        }
        return result.toString();
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
