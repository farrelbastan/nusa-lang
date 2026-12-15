package nusa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        try {
            if (args.length == 0) {
                jalankanRepl();
                return;
            }

            if (args.length == 1 && (args[0].equals("bantuan") || args[0].equals("--bantuan") || args[0].equals("-h"))) {
                tampilkanBantuan();
                return;
            }

            if (args.length == 1 && (args[0].equals("versi") || args[0].equals("--versi") || args[0].equals("-v"))) {
                System.out.println("NusaLang v1.1.0 (Nusa-VM + Biner Terenkripsi .nusx + Interactive REPL)");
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
                    ASTNode.ProgramNode ast = Compiler.selesaikanImpor(new Parser(tokens).uraiProgram(), Path.of(fileInput));
                    ast.cetakPohon("");
                }
                case "rakit" -> {
                    String fileOutput = (args.length >= 3) ? args[2] : fileInput.replace(".nusa", ".nusx");
                    String kode = Files.readString(Path.of(fileInput));
                    List<Token> tokens = new Lexer(kode).pindaiToken();
                    ASTNode.ProgramNode ast = new Parser(tokens).uraiProgram();
                    new Compiler().rakitKeNusx(ast, fileOutput, Path.of(fileInput));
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

    private static void jalankanRepl() {
        System.out.println("============================================================");
        System.out.println("  NusaLang v1.1.0 Interactive REPL (Nusa-VM Engine)         ");
        System.out.println("  Ketik kode NusaLang langsung tanpa tag <nusa>...</nusa>   ");
        System.out.println("  Perintah konsol: bantuan | reset | bersih | keluar        ");
        System.out.println("============================================================");

        NusaVM vmSesi = new NusaVM();
        Compiler compiler = new Compiler();
        Scanner scanner = new Scanner(System.in);
        StringBuilder penyanggaBlok = new StringBuilder();
        int kedalamanKurawal = 0;

        while (true) {
            System.out.print(kedalamanKurawal > 0 ? "...   " : "nusa> ");
            if (!scanner.hasNextLine()) break;
            String baris = scanner.nextLine();
            String rapi = baris.trim();

            if (kedalamanKurawal == 0) {
                if (rapi.isEmpty()) continue;
                if (rapi.equalsIgnoreCase("keluar") || rapi.equalsIgnoreCase("exit")) {
                    System.out.println("Sampai jumpa!");
                    break;
                }
                if (rapi.equalsIgnoreCase("bantuan") || rapi.equalsIgnoreCase("help")) {
                    System.out.println("Contoh penggunaan di REPL:");
                    System.out.println("  tetap nama = \"NusaLang\"");
                    System.out.println("  ubah nilai = [70, 85, 92]");
                    System.out.println("  nilai => saring(\">=\", 80) => cetak");
                    System.out.println("  reset   -> Menghapus seluruh variabel & fungsi di sesi ini");
                    System.out.println("  bersih  -> Membersihkan layar terminal");
                    System.out.println("  keluar  -> Menutup sesi REPL");
                    continue;
                }
                if (rapi.equalsIgnoreCase("reset")) {
                    vmSesi = new NusaVM();
                    System.out.println("[REPL] Memori sesi telah diatur ulang.");
                    continue;
                }
                if (rapi.equalsIgnoreCase("bersih") || rapi.equalsIgnoreCase("clear")) {
                    System.out.print("\033[H\033[2J");
                    System.out.flush();
                    continue;
                }
            }

            penyanggaBlok.append(baris).append("\n");
            kedalamanKurawal += hitungSelisihKurawal(baris);
            if (kedalamanKurawal < 0) kedalamanKurawal = 0;
            if (kedalamanKurawal > 0) continue;

            String kodePotongan = penyanggaBlok.toString().trim();
            penyanggaBlok.setLength(0);
            if (kodePotongan.isEmpty()) continue;

            eksekusiBarisRepl(kodePotongan, compiler, vmSesi);
        }
    }

    private static void eksekusiBarisRepl(String kodePotongan, Compiler compiler, NusaVM vmSesi) {
        String dibungkus = kodePotongan.startsWith("<nusa>") ? kodePotongan : "<nusa>\n" + kodePotongan + "\n</nusa>";
        try {
            rakitDanJalankanRepl(dibungkus, compiler, vmSesi);
        } catch (Exception errUtama) {
            // Jika pengguna mengetik ekspresi tunggal tanpa kata kunci "cetak" (misal: 10 + 25 atau namaVariabel)
            boolean mungkinEkspresi = !kodePotongan.contains("\n")
                    && !kodePotongan.startsWith("tetap ")
                    && !kodePotongan.startsWith("ubah ")
                    && !kodePotongan.startsWith("cetak ")
                    && !kodePotongan.startsWith("jika")
                    && !kodePotongan.startsWith("ulang")
                    && !kodePotongan.startsWith("fungsi")
                    && !kodePotongan.startsWith("@benteng") && !kodePotongan.startsWith("coba") && !kodePotongan.startsWith("impor");
            if (mungkinEkspresi) {
                try {
                    String cetakOtomatis = "<nusa>\ncetak (" + kodePotongan + ")\n</nusa>";
                    rakitDanJalankanRepl(cetakOtomatis, compiler, vmSesi);
                    return;
                } catch (Exception ignored) {
                }
            }
            System.err.println("[GALAT] " + errUtama.getMessage());
        }
    }

    private static void rakitDanJalankanRepl(String sumberNusa, Compiler compiler, NusaVM vmSesi) throws Exception {
        Path tempNusx = Files.createTempFile("nusa_repl_", ".nusx");
        try {
            List<Token> tokens = new Lexer(sumberNusa).pindaiToken();
            ASTNode.ProgramNode ast = new Parser(tokens).uraiProgram();
            compiler.rakitKeNusx(ast, tempNusx.toString());
            vmSesi.eksekusiFileNusx(tempNusx.toString(), true);
        } finally {
            Files.deleteIfExists(tempNusx);
        }
    }

    private static int hitungSelisihKurawal(String teks) {
        int selisih = 0;
        boolean dalamString = false;
        for (int i = 0; i < teks.length(); i++) {
            char c = teks.charAt(i);
            if (c == '"' && (i == 0 || teks.charAt(i - 1) != '\\')) {
                dalamString = !dalamString;
            } else if (!dalamString) {
                if (c == '{') selisih++;
                else if (c == '}') selisih--;
            }
        }
        return selisih;
    }

    private static void jalankanLangsung(String fileNusa) throws Exception {
        Path tempNusx = Files.createTempFile("nusa_exec_", ".nusx");
        try {
            String kode = Files.readString(Path.of(fileNusa));
            List<Token> tokens = new Lexer(kode).pindaiToken();
            ASTNode.ProgramNode ast = new Parser(tokens).uraiProgram();
            new Compiler().rakitKeNusx(ast, tempNusx.toString(), Path.of(fileNusa));
            new NusaVM().eksekusiFileNusx(tempNusx.toString());
        } finally {
            Files.deleteIfExists(tempNusx);
        }
    }

    private static void tampilkanBantuan() {
        System.out.println("============================================================");
        System.out.println("  BAHASA PEMROGRAMAN NUSALANG v1.1.0 (OS, Cyber & API)      ");
        System.out.println("============================================================");
        System.out.println("Penggunaan:");
        System.out.println("  nusa                              -> Masuk ke mode interaktif (REPL)");
        System.out.println("  nusa <file.nusa>                  -> Jalankan langsung kode sumber");
        System.out.println("  nusa <file.nusx>                  -> Eksekusi biner aman secara langsung");
        System.out.println("  nusa rakit <file.nusa> [out.nusx] -> Kompilasi & acak ke .nusx");
        System.out.println("  nusa eksekusi <file.nusx>         -> Jalankan biner aman di Nusa-VM");
        System.out.println("  nusa ast <file.nusa>              -> Lihat pohon logika AST");
        System.out.println("  nusa versi                        -> Cek versi mesin NusaLang");
        System.out.println("  nusa bantuan                      -> Tampilkan panduan perintah ini");
    }
}