package com.suteambag;

import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class TeamLogger {

    private final File logsDir;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public TeamLogger(SuTeamBag plugin) {
        this.logsDir = new File(plugin.getDataFolder(), "logs");
        logsDir.mkdirs();
    }

    private File getLogFile(String teamName) {
        return new File(logsDir, teamName + ".log");
    }

    public void log(String teamName, String playerName, String action, String itemName, int amount) {
        String time = LocalDateTime.now().format(TIME_FMT);
        String line = "[" + time + "] " + playerName + " " + action + " " + itemName + " x" + amount;

        try (FileWriter fw = new FileWriter(getLogFile(teamName), true);
             BufferedWriter bw = new BufferedWriter(fw)) {
            bw.write(line);
            bw.newLine();
        } catch (IOException e) {
            // ignore
        }
    }

    public List<String> getLogs(String teamName, int maxLines) {
        File file = getLogFile(teamName);
        if (!file.exists()) return Collections.emptyList();

        List<String> lines = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                lines.add(line);
            }
        } catch (IOException e) {
            return Collections.emptyList();
        }

        // 返回最新的N条
        if (lines.size() > maxLines) {
            return lines.subList(lines.size() - maxLines, lines.size());
        }
        return lines;
    }

    public void clearLogs(String teamName) {
        File file = getLogFile(teamName);
        if (file.exists()) {
            file.delete();
        }
    }
}
