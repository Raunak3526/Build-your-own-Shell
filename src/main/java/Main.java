import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;

public class Main {
    private static boolean isBuiltin(String cmd) {
        return cmd.equals("echo") || cmd.equals("exit") || cmd.equals("type");
    }

    private static String findExecutable(String cmd) {
        String path = System.getenv("PATH");
        if (path == null || path.isEmpty()) {
            return null;
        }
        
        String[] directories = path.split(File.pathSeparator);
        for (String dir : directories) {
            File file = new File(dir, cmd);
            if (file.exists() && file.canExecute()) {
                return file.getAbsolutePath();
            }
        }
        return null;
    }

    private static void executeExternalCommand(String[] cmdParts) throws IOException, InterruptedException {
        String executablePath = findExecutable(cmdParts[0]);
        if (executablePath == null) {
            System.out.println(cmdParts[0] + ": command not found");
            return;
        }

        ProcessBuilder pb = new ProcessBuilder(cmdParts);
        pb.command().set(0, executablePath);
        pb.inheritIO();
        Process process = pb.start();
        process.waitFor();
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(System.in));

        while (true) {
            System.out.print("$ ");
            System.out.flush();

            String command = reader.readLine();

            if (command == null) {
                break;
            }

            command = command.trim();
            if (command.equals("exit")) {
                break;
            } else if (command.startsWith("echo ")) {
                System.out.println(command.substring(5));
            } else if (command.equals("echo")) {
                System.out.println("");
            } else if (command.startsWith("type ")) {
                String arg = command.substring(5).trim();
                if (isBuiltin(arg)) {
                    System.out.println(arg + " is a shell builtin");
                } else {
                    String executablePath = findExecutable(arg);
                    if (executablePath != null) {
                        System.out.println(arg + " is " + executablePath);
                    } else {
                        System.out.println(arg + ": not found");
                    }
                }
            } else {
                String[] cmdParts = command.split("\\s+");
                executeExternalCommand(cmdParts);
            }
        }
    }
}