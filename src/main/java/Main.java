import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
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

    private static File resolvePath(String path) {
        File file = new File(path);
        return file.isAbsolute() ? file : new File(currentDirectory, path);
    }

    private static File[] extractRedirects(List<String> tokens) {
        File stdoutFile = null;
        File stderrFile = null;

        for (int i = 0; i < tokens.size();) {
            String tok = tokens.get(i);
            String filename = null;
            if (tok.equals(">") || tok.equals("1>")) {
                if (i + 1 < tokens.size()) {
                    filename = tokens.get(i + 1);
                    tokens.remove(i + 1);
                }
                tokens.remove(i);
                stdoutFile = filename != null ? resolvePath(filename) : null;
                continue;
            }
            if (tok.equals("2>")) {
                if (i + 1 < tokens.size()) {
                    filename = tokens.get(i + 1);
                    tokens.remove(i + 1);
                }
                tokens.remove(i);
                stderrFile = filename != null ? resolvePath(filename) : null;
                continue;
            }
            if (tok.startsWith("1>") && tok.length() > 2) {
                filename = tok.substring(2);
                tokens.remove(i);
                stdoutFile = resolvePath(filename);
                continue;
            }
            if (tok.startsWith("2>") && tok.length() > 2) {
                filename = tok.substring(2);
                tokens.remove(i);
                stderrFile = resolvePath(filename);
                continue;
            }
            if (tok.startsWith(">") && tok.length() > 1) {
                filename = tok.substring(1);
                tokens.remove(i);
                stdoutFile = resolvePath(filename);
                continue;
            }
            i++;
        }

        return new File[] { stdoutFile, stderrFile };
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

    private static void executeExternalCommand(String[] cmdParts, File outputFile, File errorFile) throws IOException, InterruptedException {
        String executablePath = findExecutable(cmdParts[0]);
        if (executablePath == null) {
            System.err.println(cmdParts[0] + ": command not found");
            return;
        }

        // Get the directory of the executable
        File execFile = new File(executablePath);
        String execDir = execFile.getParent();

        ProcessBuilder pb = new ProcessBuilder(cmdParts);
        String currentPath = System.getenv("PATH");
        String newPath = execDir + File.pathSeparator + currentPath;
        pb.environment().put("PATH", newPath);
        pb.directory(new File(currentDirectory));
        if (outputFile != null) {
            pb.redirectOutput(outputFile);
        } else {
            pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
        }
        if (errorFile != null) {
            pb.redirectError(errorFile);
        } else {
            pb.redirectError(ProcessBuilder.Redirect.INHERIT);
        }
        Process process = pb.start();
        process.waitFor();
    }

    private static void runBuiltin(List<String> tokens, File outputFile, File errorFile) throws IOException {
        String cmd = tokens.get(0);
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        PrintStream fileOut = null;
        PrintStream fileErr = null;
        try {
            if (outputFile != null) {
                fileOut = new PrintStream(new FileOutputStream(outputFile, false));
                System.setOut(fileOut);
            }
            if (errorFile != null) {
                fileErr = new PrintStream(new FileOutputStream(errorFile, false));
                System.setErr(fileErr);
            }
            switch (cmd) {
                case "echo" -> {
                    List<String> echoArgs = tokens.size() > 1 ? tokens.subList(1, tokens.size()) : List.of();
                    System.out.println(String.join(" ", echoArgs));
                }
                case "type" -> {
                    if (tokens.size() < 2) {
                        break;
                    }
                    String arg = tokens.get(1);
                    if (isBuiltin(arg)) {
                        System.out.println(arg + " is a shell builtin");
                    } else {
                        String executablePath = findExecutable(arg);
                        if (executablePath != null) {
                            System.out.println(arg + " is " + executablePath);
                        } else {
                            System.err.println(arg + ": not found");
                        }
                    }
                }
                case "pwd" -> System.out.println(currentDirectory);
                case "cd" -> {
                    if (tokens.size() < 2) {
                        break;
                    }
                    String path = tokens.get(1);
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
                    File targetDir = new File(path).isAbsolute() ? new File(path) : new File(currentDirectory, path);
                    try {
                        String resolvedPath = targetDir.getCanonicalPath();
                        File resolvedDir = new File(resolvedPath);
                        if (resolvedDir.exists() && resolvedDir.isDirectory()) {
                            currentDirectory = resolvedPath;
                        } else {
                            System.err.println("cd: " + path + ": No such file or directory");
                        }
                    } catch (IOException e) {
                        System.err.println("cd: " + path + ": No such file or directory");
                    }
                }
            }
        } finally {
            if (fileOut != null) {
                fileOut.close();
                System.setOut(originalOut);
            }
            if (fileErr != null) {
                fileErr.close();
                System.setErr(originalErr);
            }
        }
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
            if (command.isEmpty()) {
                continue;
            }

            List<String> tokens = parseArguments(command);
            File[] redirects = extractRedirects(tokens);
            File outputFile = redirects[0];
            File errorFile = redirects[1];
            if (tokens.isEmpty()) {
                continue;
            }

            String first = tokens.get(0);
            if (first.equals("exit")) {
                break;
            } else if (isBuiltin(first)) {
                runBuiltin(tokens, outputFile, errorFile);
            } else {
                String[] cmdParts = tokens.toArray(new String[0]);
                executeExternalCommand(cmdParts, outputFile, errorFile);
            }
        }
    }
}