import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

public class Main {
    private static String currentDirectory = System.getProperty("user.dir");

    private static boolean isBuiltin(String cmd) {
        return cmd.equals("echo") || cmd.equals("exit") || cmd.equals("type") || cmd.equals("pwd") || cmd.equals("cd");
    }

    private static List<String> parseArguments(String input) {
        List<String> args = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean escaped = false;
        
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            
            if (escaped) {
                current.append(c);
                escaped = false;
            } else if (c == '\\' && inDoubleQuote && !inSingleQuote) {
                if (i + 1 < input.length()) {
                    char next = input.charAt(i + 1);
                    if (next == '"' || next == '\\') {
                        current.append(next);
                        i++;
                        continue;
                    }
                }
                current.append('\\');
            } else if (c == '\\' && !inSingleQuote && !inDoubleQuote) {
                escaped = true;
            } else if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
            } else if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
            } else if (Character.isWhitespace(c) && !inSingleQuote && !inDoubleQuote) {
                if (current.length() > 0) {
                    args.add(current.toString());
                    current = new StringBuilder();
                }
            } else {
                current.append(c);
            }
        }
        
        if (escaped) {
            current.append('\\');
        }
        
        if (current.length() > 0) {
            args.add(current.toString());
        }
        
        return args;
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

        // Get the directory of the executable
        File execFile = new File(executablePath);
        String execDir = execFile.getParent();

        ProcessBuilder pb = new ProcessBuilder(cmdParts);
        // Add the executable's directory to the front of PATH so it can be found
        String currentPath = System.getenv("PATH");
        String newPath = execDir + File.pathSeparator + currentPath;
        pb.environment().put("PATH", newPath);
        pb.directory(new File(currentDirectory));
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
                String argsStr = command.substring(5);
                List<String> echoArgs = parseArguments(argsStr);
                System.out.println(String.join(" ", echoArgs));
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
            } else if (command.equals("pwd")) {
                System.out.println(currentDirectory);
            } else if (command.startsWith("cd ")) {
                String path = command.substring(3).trim();
                
                // Handle ~ expansion
                if (path.equals("~") || path.startsWith("~/")) {
                    String homeDir = System.getenv("HOME");
                    if (homeDir != null) {
                        if (path.equals("~")) {
                            path = homeDir;
                        } else {
                            path = homeDir + path.substring(1);
                        }
                    }
                }
                
                File targetDir;
                if (new File(path).isAbsolute()) {
                    targetDir = new File(path);
                } else {
                    targetDir = new File(currentDirectory, path);
                }
                try {
                    String resolvedPath = targetDir.getCanonicalPath();
                    File resolvedDir = new File(resolvedPath);
                    if (resolvedDir.exists() && resolvedDir.isDirectory()) {
                        currentDirectory = resolvedPath;
                    } else {
                        System.out.println("cd: " + path + ": No such file or directory");
                    }
                } catch (IOException e) {
                    System.out.println("cd: " + path + ": No such file or directory");
                }
            } else {
                List<String> cmdList = parseArguments(command);
                String[] cmdParts = cmdList.toArray(new String[0]);
                executeExternalCommand(cmdParts);
            }
        }
    }
}