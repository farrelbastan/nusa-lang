package nusa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        try {
            if (args.length == 0) {
                tampilkanBantuan();
                return;
            }

            if (args.length == 1 && (args[0].equals("versi") || args[0].equals("--versi") || args[0].equals("-v"))) {
                System.out.println("Nusa Programming Language v0.3 (Nusa-VM + Biner Terenkripsi .nusx)");
                return;
            }

            // Eksekusi langsung file biner: "nusa program.nusx"
            if (args.length == 1 && args[0].endsWith(".nusx")) {
                new NusaVM().eksekusiFileNusx(args[0]);
                return;
            }

            // Eksekusi langsung kode sumber: "nusa program.nusa"
            if (args.length == 1 && args[0].endsWith(".nusa")) {
                jalankanLangsung(args[0]);
                return;
            }

            String perintah = args[0];
            if (args.length < 2) {
                tampilkanBantuan();
                return;
            }
            String fileInput = args[1];

            switch (perintah) {
                case "ast" -> {
                    String kode = Files.readString(Path.of(fileInput));
                    List<Token> tokens = new Lexer(kode).pindaiToken();
                    ASTNode.ProgramNode ast = new Parser(tokens).uraiProgram();
                    ast.cetakPohon("");
                }
                case "rakit" -> {
                    String fileOutput = (args.length >= 3) ? args[2] : fileInput.replace(".nusa", ".nusx");
                    String kode = Files.readString(Path.of(fileInput));
                    List<Token> tokens = new Lexer(kode).pindaiToken();
                    ASTNode.ProgramNode ast = new Parser(tokens).uraiProgram();
                    new Compiler().rakitKeNusx(ast, fileOutput);
                    System.out.println("[SUKSES] '" + fileInput + "' berhasil dirakit & diacak menjadi '" + fileOutput + "'");
                }
                case "eksekusi" -> {
                    new NusaVM().eksekusiFileNusx(fileInput);
                }
                default -> {
                    System.err.println("[NUSA] Perintah tidak dikenal: '" + perintah + "'");
                    tampilkanBantuan();
                }
            }
        } catch (Exception e) {
            System.err.println("\n[NUSA ERROR] " + e.getMessage());
            System.exit(1);
        }
    }

    private static void jalankanLangsung(String fileNusa) throws Exception {
        Path tempNusx = Files.createTempFile("nusa_exec_", ".nusx");
        try {
            String kode = Files.readString(Path.of(fileNusa));
            List<Token> tokens = new Lexer(kode).pindaiToken();
            ASTNode.ProgramNode ast = new Parser(tokens).uraiProgram();
            new Compiler().rakitKeNusx(ast, tempNusx.toString());
            new NusaVM().eksekusiFileNusx(tempNusx.toString());
        } finally {
            Files.deleteIfExists(tempNusx);
        }
    }

    private static void tampilkanBantuan() {
        System.out.println("======================================================");
        System.out.println("  BAHASA PEMROGRAMAN NUSA v0.3 (OS, Cyber & API)      ");
        System.out.println("======================================================");
        System.out.println("Penggunaan:");
        System.out.println("  nusa <file.nusa>                      -> Jalankan langsung kode sumber");
        System.out.println("  nusa <file.nusx>                      -> Eksekusi biner aman secara langsung");
        System.out.println("  nusa rakit <file.nusa> [file.nusx]    -> Kompilasi & acak ke .nusx");
        System.out.println("  nusa eksekusi <file.nusx>             -> Jalankan biner aman di Nusa-VM");
        System.out.println("  nusa ast <file.nusa>                  -> Lihat pohon logika AST");
        System.out.println("  nusa versi                            -> Cek versi mesin Nusa");
    }
}
