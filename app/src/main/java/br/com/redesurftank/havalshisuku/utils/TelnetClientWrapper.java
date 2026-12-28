package br.com.redesurftank.havalshisuku.utils;

import android.util.Log;

import org.apache.commons.net.telnet.TelnetClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class TelnetClientWrapper {

    private static final String TAG = "TelnetClientWrapper";

    private TelnetClient telnetClient;
    private InputStream in;
    private OutputStream out;

    public void connect(String host, int port) throws IOException {
        connect(host, port, 1000);
    }

    public void connect(String host, int port, int timeoutMs) throws IOException {
        telnetClient = new TelnetClient();
        telnetClient.setConnectTimeout(timeoutMs);
        telnetClient.connect(host, port);
        in = telnetClient.getInputStream();
        out = telnetClient.getOutputStream();
    }

    private String stripAnsi(String s) {
        return s.replaceAll("\\u001B\\[[;\\d]*[ -/]*[@-~]", "");
    }

    public String executeCommand(String command) throws IOException, InterruptedException {
        return executeCommand(command, 5000);
    }

    public String executeCommand(String command, long timeoutMs) throws IOException, InterruptedException {
        if (telnetClient == null) {
            throw new IllegalStateException("Connection not established");
        }
        out.write((command + "\r\n").getBytes());
        out.flush();

        byte[] bufferBytes = new byte[1024];
        StringBuilder buffer = new StringBuilder();
        StringBuilder clean = new StringBuilder();
        List<String> lines = new ArrayList<>();
        String prompt = ":/ #";
        long startTime = System.currentTimeMillis();
        long timeout = timeoutMs;

        while (System.currentTimeMillis() - startTime < timeout) {
            if (in.available() > 0) {
                int bytesRead = in.read(bufferBytes);
                if (bytesRead == -1) break;
                buffer.append(new String(bufferBytes, 0, bytesRead));
                Log.d(TAG, "Actual buffer: " + buffer);

                int newlineIndex;
                while ((newlineIndex = buffer.indexOf("\n")) != -1) {
                    String line = buffer.substring(0, newlineIndex).trim();
                    lines.add(line);
                    buffer.delete(0, newlineIndex + 1);
                }
            }

            String potentialLast = buffer.toString().trim();
            boolean promptInBuffer = potentialLast.endsWith(prompt);
            boolean promptFoundLocal = promptInBuffer || (!lines.isEmpty() && lines.get(lines.size() - 1).endsWith(prompt));

            if (promptFoundLocal) {
                int startIndex = 0;
                String fullEcho = prompt + " " + command;
                if (lines.contains(fullEcho)) {
                    startIndex = lines.indexOf(fullEcho) + 1;
                } else if (lines.contains(command)) {
                    startIndex = lines.indexOf(command) + 1;
                }
                int endIndex = promptInBuffer ? lines.size() : lines.size() - 1;
                for (int i = startIndex; i < endIndex; i++) {
                    String line = lines.get(i);
                    if (line.isEmpty() || line.endsWith(prompt)) continue;
                    clean.append(line).append("\n");
                }
                Log.w(TAG, "Prompt found. Lines: " + String.join(", ", lines));
                return clean.toString().trim();
            }

            Thread.sleep(10);
        }

        Log.e(TAG, "Timeout waiting for prompt. Lines: " + String.join(", ", lines) + " Buffer: " + buffer);
        throw new IOException("Timeout waiting for prompt");
    }


    /**
     * Runs [command] and returns its output lines, read until [marker] arrives as a line of its
     * own. Unlike [executeCommand], the login prompt telnetd sends on connect does not end the
     * read early (that returned "" before the command ran). The marker is matched as a whole
     * line because telnet echoes the command line, which also contains it.
     */
    public String executeUntilMarker(String command, String marker, long timeoutMs)
            throws IOException, InterruptedException {
        if (telnetClient == null) {
            throw new IllegalStateException("Connection not established");
        }
        // Typed as A""A_..: the shell prints the marker, while the echoed (possibly wrapped)
        // command line can never be exactly it.
        String typedMarker = marker.charAt(0) + "\"\"" + marker.substring(1);
        out.write((command + "; echo " + typedMarker + "\r\n").getBytes());
        out.flush();

        byte[] bufferBytes = new byte[1024];
        StringBuilder buffer = new StringBuilder();
        StringBuilder output = new StringBuilder();
        long startTime = System.currentTimeMillis();
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            if (in.available() > 0) {
                int bytesRead = in.read(bufferBytes);
                if (bytesRead == -1) break;
                buffer.append(new String(bufferBytes, 0, bytesRead));
                int newlineIndex;
                while ((newlineIndex = buffer.indexOf("\n")) != -1) {
                    String line = stripAnsi(buffer.substring(0, newlineIndex)).trim();
                    buffer.delete(0, newlineIndex + 1);
                    if (line.equals(marker)) return output.toString().trim();
                    output.append(line).append("\n");
                }
            } else {
                Thread.sleep(10);
            }
        }
        throw new IOException("Timeout waiting for " + marker + ". Output: " + output + buffer);
    }

    public void disconnect() throws IOException {
        if (telnetClient != null) {
            telnetClient.disconnect();
        }
    }
}