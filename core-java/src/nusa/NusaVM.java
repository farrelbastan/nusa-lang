package nusa;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Stack;

import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

public class NusaVM {

    private static class MemoriBenteng {
        byte[] dataRahasia;
        boolean sekaliPakai;
        boolean sudahDibaca;

        MemoriBenteng(byte[] dataRahasia, boolean sekaliPakai) {
            this.dataRahasia = dataRahasia;
            this.sekaliPakai = sekaliPakai;
            this.sudahDibaca = false;
        }
    }

    private static class DefinisiFungsi {
        final String nama;
        final List<String> parameter;
        final byte[] bytecode;

        DefinisiFungsi(String nama, List<String> parameter, byte[] bytecode) {
            this.nama = nama;
            this.parameter = parameter;
            this.bytecode = bytecode;
        }
    }

    private static class BingkaiMemori {
        final Map<String, Object> variabel = new HashMap<>();
        final Set<String> tetap = new HashSet<>();
    }

    private static class RuteHttp {
        final String tipeKonten;
        final String isiRespon;

        RuteHttp(String tipeKonten, String isiRespon) {
            this.tipeKonten = tipeKonten;
            this.isiRespon = isiRespon;
        }
    }

    private static class PenanganGalat {
        final int alamatTangkap;
        final int kedalamanStack;
        final int kedalamanBingkai;
        final int tingkatPanggilan;
        final boolean dalamBenteng;

        PenanganGalat(int alamatTangkap, int kedalamanStack, int kedalamanBingkai, int tingkatPanggilan, boolean dalamBenteng) {
            this.alamatTangkap = alamatTangkap;
            this.kedalamanStack = kedalamanStack;
            this.kedalamanBingkai = kedalamanBingkai;
            this.tingkatPanggilan = tingkatPanggilan;
            this.dalamBenteng = dalamBenteng;
        }
    }

    private final Deque<PenanganGalat> tumpukanTangkap = new ArrayDeque<>();
    private int kedalamanPanggilan = 0;
    private final BingkaiMemori memoriGlobal = new BingkaiMemori();
    private final Deque<BingkaiMemori> tumpukanBingkai = new ArrayDeque<>();
    private final Stack<Object> stackNilai = new Stack<>();
    private final Map<String, DefinisiFungsi> tabelFungsi = new HashMap<>();
    private final Map<String, MemoriBenteng> brankasBenteng = new HashMap<>();
    private final Map<String, RuteHttp> daftarRuteHttp = new LinkedHashMap<>();
    private boolean dalamZonaBenteng = false;

    public void eksekusiFileNusx(String fileNusx) throws Exception {
        eksekusiFileNusx(fileNusx, false);
    }

    public void eksekusiFileNusx(String fileNusx, boolean modeRepl) throws Exception {
        byte[] seluruhByte = Files.readAllBytes(Path.of(fileNusx));
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(seluruhByte));

        byte[] header = new byte[4];
        in.readFully(header);
        if (!new String(header, StandardCharsets.US_ASCII).equals("NUSX")) {
            throw new RuntimeException("Error Nusa-VM: File rusak atau bukan format biner .nusx yang sah!");
        }
        int versiFormat = in.readByte();

        byte[] kunciSesi = new byte[16];
        in.readFully(kunciSesi);

        int panjangTabel = in.readInt();
        byte[] tabelTerenkripsi = new byte[panjangTabel];
        in.readFully(tabelTerenkripsi);
        byte[] tabelAsli = Compiler.prosesSandi(tabelTerenkripsi, kunciSesi);

        DataInputStream inTabel = new DataInputStream(new ByteArrayInputStream(tabelAsli));
        int jumlahOp = inTabel.readUnsignedByte();
        Map<Byte, OpCode> kamusOpcode = new HashMap<>();
        OpCode[] daftarOp = OpCode.values();
        for (int i = 0; i < jumlahOp; i++) {
            kamusOpcode.put(inTabel.readByte(), daftarOp[inTabel.readUnsignedByte()]);
        }

        int panjangFungsi = in.readInt();
        byte[] fungsiTerenkripsi = new byte[panjangFungsi];
        in.readFully(fungsiTerenkripsi);
        byte[] fungsiAsli = Compiler.prosesSandi(fungsiTerenkripsi, kunciSesi);

        DataInputStream inFungsi = new DataInputStream(new ByteArrayInputStream(fungsiAsli));
        int jumlahFungsi = inFungsi.readInt();
        for (int i = 0; i < jumlahFungsi; i++) {
            String namaFn = inFungsi.readUTF();
            int jmlParam = inFungsi.readInt();
            List<String> params = new ArrayList<>();
            for (int p = 0; p < jmlParam; p++) params.add(inFungsi.readUTF());
            int lenKode = inFungsi.readInt();
            byte[] kodeFn = new byte[lenKode];
            inFungsi.readFully(kodeFn);
            tabelFungsi.put(namaFn, new DefinisiFungsi(namaFn, params, kodeFn));
        }

        int panjangPayload = in.readInt();
        byte[] payloadTerenkripsi = new byte[panjangPayload];
        in.readFully(payloadTerenkripsi);
        byte[] payloadAsli = Compiler.prosesSandi(payloadTerenkripsi, kunciSesi);

        if (!modeRepl) {
            System.out.println("[NUSA-VM v1.1 | Format ." + versiFormat + "] Memuat biner terenkripsi '" + fileNusx + "'...");
        }
        tumpukanTangkap.clear();
        kedalamanPanggilan = 0;
        tumpukanBingkai.clear();
        tumpukanBingkai.push(memoriGlobal);
        stackNilai.clear();
        dalamZonaBenteng = false;
        jalankanBytecode(payloadAsli, kamusOpcode);
    }

    private void jalankanBytecode(byte[] kode, Map<Byte, OpCode> kamusOpcode) throws Exception {
        int ip = 0;
        int tingkatIni = ++kedalamanPanggilan;

        try {
            while (ip < kode.length) {
                try {
                    byte kodeMentah = kode[ip++];
                    OpCode instruksi = kamusOpcode.get(kodeMentah);
                    if (instruksi == null) {
                        throw new RuntimeException("Pelanggaran Integritas VM: Opcode ilegal terdeteksi!");
                    }

                    switch (instruksi) {
                        case PASANG_TANGKAP -> {
                            int alamatTangkap = bacaInt(kode, ip);
                            ip += 4;
                            tumpukanTangkap.push(new PenanganGalat(
                                alamatTangkap,
                                stackNilai.size(),
                                tumpukanBingkai.size(),
                                tingkatIni,
                                dalamZonaBenteng
                            ));
                        }
                        case LEPAS_TANGKAP -> {
                            if (!tumpukanTangkap.isEmpty() && tumpukanTangkap.peek().tingkatPanggilan == tingkatIni) {
                                tumpukanTangkap.pop();
                            }
                        }
                case MUAT_KONSTANTA -> {
                    int tipe = kode[ip++] & 0xFF;
                    if (tipe == 1) {
                        stackNilai.push(bacaDouble(kode, ip));
                        ip += 8;
                    } else if (tipe == 2) {
                        int len = bacaInt(kode, ip);
                        ip += 4;
                        stackNilai.push(new String(kode, ip, len, StandardCharsets.UTF_8));
                        ip += len;
                    } else if (tipe == 3) {
                        stackNilai.push((kode[ip++] & 0xFF) == 1);
                    } else {
                        stackNilai.push(null);
                    }
                }
                case MUAT_VAR -> {
                    int len = bacaInt(kode, ip);
                    ip += 4;
                    String nama = new String(kode, ip, len, StandardCharsets.UTF_8);
                    ip += len;
                    stackNilai.push(ambilVariabel(nama));
                }
                case SIMPAN_TETAP -> {
                    int len = bacaInt(kode, ip);
                    ip += 4;
                    String nama = new String(kode, ip, len, StandardCharsets.UTF_8);
                    ip += len;
                    BingkaiMemori aktif = tumpukanBingkai.peek();
                    aktif.variabel.put(nama, stackNilai.pop());
                    aktif.tetap.add(nama);
                }
                case SIMPAN_UBAH -> {
                    int len = bacaInt(kode, ip);
                    ip += 4;
                    String nama = new String(kode, ip, len, StandardCharsets.UTF_8);
                    ip += len;
                    BingkaiMemori aktif = tumpukanBingkai.peek();
                    if (aktif.tetap.contains(nama)) {
                        throw new RuntimeException("Error Nusa-VM: Variabel tetap '" + nama + "' tidak boleh dideklarasikan ulang!");
                    }
                    aktif.variabel.put(nama, stackNilai.pop());
                }
                case UBAH_NILAI -> {
                    int len = bacaInt(kode, ip);
                    ip += 4;
                    String nama = new String(kode, ip, len, StandardCharsets.UTF_8);
                    ip += len;
                    perbaruiVariabel(nama, stackNilai.pop());
                }
                case BUAT_DAFTAR -> {
                    int jumlah = bacaInt(kode, ip);
                    ip += 4;
                    Object[] elemen = new Object[jumlah];
                    for (int i = jumlah - 1; i >= 0; i--) {
                        elemen[i] = stackNilai.pop();
                    }
                    stackNilai.push(new ArrayList<>(Arrays.asList(elemen)));
                }
                case BUAT_KAMUS -> {
                    int jumlah = bacaInt(kode, ip);
                    ip += 4;
                    String[] kunciArr = new String[jumlah];
                    Object[] nilaiArr = new Object[jumlah];
                    for (int i = jumlah - 1; i >= 0; i--) {
                        nilaiArr[i] = stackNilai.pop();
                        kunciArr[i] = formatTeks(stackNilai.pop());
                    }
                    Map<String, Object> kamus = new LinkedHashMap<>();
                    for (int i = 0; i < jumlah; i++) kamus.put(kunciArr[i], nilaiArr[i]);
                    stackNilai.push(kamus);
                }
                case AKSES_INDEKS -> {
                    Object idxObj = stackNilai.pop();
                    Object targetObj = stackNilai.pop();
                    if (targetObj instanceof Map<?, ?> map) {
                        stackNilai.push(map.get(formatTeks(idxObj)));
                    } else {
                        List<Object> daftar = keDaftar(targetObj, "akses indeks");
                        int idx = (int) keAngka(idxObj, "indeks");
                        if (idx < 0 || idx >= daftar.size()) throw new RuntimeException("Error Nusa-VM: Indeks " + idx + " di luar batas daftar (ukuran: " + daftar.size() + ")");
                        stackNilai.push(daftar.get(idx));
                    }
                }
                case UBAH_INDEKS -> {
                    Object nilaiBaru = stackNilai.pop();
                    Object idxObj = stackNilai.pop();
                    Object targetObj = stackNilai.pop();
                    if (targetObj instanceof Map<?, ?> map) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> kamus = (Map<String, Object>) map;
                        kamus.put(formatTeks(idxObj), nilaiBaru);
                    } else {
                        List<Object> daftar = keDaftar(targetObj, "ubah indeks");
                        int idx = (int) keAngka(idxObj, "indeks");
                        if (idx < 0 || idx >= daftar.size()) throw new RuntimeException("Error Nusa-VM: Indeks " + idx + " di luar batas daftar!");
                        daftar.set(idx, nilaiBaru);
                    }
                }
                case OPERASI -> {
                    int len = bacaInt(kode, ip);
                    ip += 4;
                    String op = new String(kode, ip, len, StandardCharsets.UTF_8);
                    ip += len;
                    Object kanan = stackNilai.pop();
                    Object kiri = stackNilai.pop();
                    stackNilai.push(hitungOperasi(kiri, op, kanan));
                }
                case LOMPAT -> {
                    ip = bacaInt(kode, ip);
                }
                case LOMPAT_JIKA_SALAH -> {
                    int tujuan = bacaInt(kode, ip);
                    ip += 4;
                    if (!keBoolean(stackNilai.pop())) {
                        ip = tujuan;
                    }
                }
                case PANGGIL_FUNGSI -> {
                    int len = bacaInt(kode, ip);
                    ip += 4;
                    String namaFn = new String(kode, ip, len, StandardCharsets.UTF_8);
                    ip += len;
                    int jumlahArg = bacaInt(kode, ip);
                    ip += 4;

                    Object[] args = new Object[jumlahArg];
                    for (int i = jumlahArg - 1; i >= 0; i--) {
                        args[i] = stackNilai.pop();
                    }

                    if (adalahFungsiBawaan(namaFn)) {
                        Object hasilBawaan = eksekusiFungsiBawaan(namaFn, args);
                        stackNilai.push(hasilBawaan);
                        continue;
                    }

                    DefinisiFungsi fn = tabelFungsi.get(namaFn);
                    if (fn == null) {
                        throw new RuntimeException("Error Nusa-VM: Fungsi '" + namaFn + "' tidak ditemukan!");
                    }
                    if (fn.parameter.size() != jumlahArg) {
                        throw new RuntimeException("Error Nusa-VM: Fungsi '" + namaFn + "' butuh " + fn.parameter.size() + " argumen, diterima " + jumlahArg);
                    }

                    BingkaiMemori bingkaiLokal = new BingkaiMemori();
                    for (int i = 0; i < jumlahArg; i++) {
                        bingkaiLokal.variabel.put(fn.parameter.get(i), args[i]);
                    }

                    tumpukanBingkai.push(bingkaiLokal);
                    jalankanBytecode(fn.bytecode, kamusOpcode);
                    tumpukanBingkai.pop();
                }
                case BALAS -> {
                    return;
                }
                case BUANG_PUNCAK -> {
                    if (!stackNilai.isEmpty()) stackNilai.pop();
                }
                case CETAK -> {
                    System.out.println("[NUSA-OUT] " + formatTeks(stackNilai.pop()));
                }
                case MASUK_BENTENG -> {
                    int len = bacaInt(kode, ip);
                    ip += 4;
                    String cfg = new String(kode, ip, len, StandardCharsets.UTF_8);
                    ip += len;
                    dalamZonaBenteng = true;
                    System.out.println("[BENTENG] Mengaktifkan isolasi memori (" + cfg + ")");
                }
                case IKAT_SEKALI -> {
                    wajibDalamBenteng();
                    int lenVar = bacaInt(kode, ip);
                    ip += 4;
                    String varNama = new String(kode, ip, lenVar, StandardCharsets.UTF_8);
                    ip += lenVar;
                    int lenSmb = bacaInt(kode, ip);
                    ip += 4;
                    String sumber = new String(kode, ip, lenSmb, StandardCharsets.UTF_8);
                    ip += lenSmb;

                    byte[] entropi = new byte[32];
                    new SecureRandom().nextBytes(entropi);
                    brankasBenteng.put(varNama, new MemoriBenteng(entropi, true));
                    System.out.println("[BENTENG] '" + varNama + "' diikat via '" + sumber + "' (Mode: SEKALI-PAKAI)");
                }
                case ALIR_SANDI -> {
                    wajibDalamBenteng();
                    int lenTgt = bacaInt(kode, ip);
                    ip += 4;
                    String target = new String(kode, ip, lenTgt, StandardCharsets.UTF_8);
                    ip += lenTgt;
                    int jumlahLangkah = bacaInt(kode, ip);
                    ip += 4;

                    MessageDigest digester = MessageDigest.getInstance("SHA-256");
                    for (int i = 0; i < jumlahLangkah; i++) {
                        int lenL = bacaInt(kode, ip);
                        ip += 4;
                        String langkah = new String(kode, ip, lenL, StandardCharsets.UTF_8);
                        ip += lenL;

                        for (String kunciVar : brankasBenteng.keySet()) {
                            if (langkah.contains(kunciVar)) {
                                MemoriBenteng mb = brankasBenteng.get(kunciVar);
                                if (mb.sekaliPakai && mb.sudahDibaca) {
                                    throw new RuntimeException("PELANGGARAN KEAMANAN: Variabel sekali-pakai '" + kunciVar + "' sudah hangus!");
                                }
                                mb.sudahDibaca = true;
                                digester.update(mb.dataRahasia);
                            }
                        }
                        digester.update(langkah.getBytes(StandardCharsets.UTF_8));
                    }

                    byte[] hasilSegel = digester.digest();
                    brankasBenteng.put(target, new MemoriBenteng(hasilSegel, false));
                    System.out.println("[BENTENG] Aliran sandi (~>) menyegel '" + target + "' -> " + keHexPendek(hasilSegel));
                }
                case MUSNAH_RAM -> {
                    wajibDalamBenteng();
                    int lenTgt = bacaInt(kode, ip);
                    ip += 4;
                    String target = new String(kode, ip, lenTgt, StandardCharsets.UTF_8);
                    ip += lenTgt;

                    MemoriBenteng mb = brankasBenteng.remove(target);
                    if (mb != null) Arrays.fill(mb.dataRahasia, (byte) 0);
                    System.out.println("[BENTENG] Memori '" + target + "' dimusnahkan dari RAM (!~)");
                }
                case KELUAR_BENTENG -> {
                    dalamZonaBenteng = false;
                    System.out.println("[BENTENG] Isolasi memori ditutup dengan aman.");
                }
                                        case SELESAI -> {
                            return;
                        }
                    }
                } catch (Exception e) {
                    if (!tumpukanTangkap.isEmpty() && tumpukanTangkap.peek().tingkatPanggilan == tingkatIni) {
                        PenanganGalat penangan = tumpukanTangkap.pop();
                        while (stackNilai.size() > penangan.kedalamanStack) {
                            stackNilai.pop();
                        }
                        while (tumpukanBingkai.size() > penangan.kedalamanBingkai) {
                            tumpukanBingkai.pop();
                        }
                        dalamZonaBenteng = penangan.dalamBenteng;
                        String pesan = (e.getMessage() != null && !e.getMessage().isEmpty())
                                ? e.getMessage()
                                : e.getClass().getSimpleName();
                        stackNilai.push(pesan);
                        ip = penangan.alamatTangkap;
                    } else {
                        throw e;
                    }
                }
            }
        } finally {
            while (!tumpukanTangkap.isEmpty() && tumpukanTangkap.peek().tingkatPanggilan >= tingkatIni) {
                tumpukanTangkap.pop();
            }
            kedalamanPanggilan--;
        }
    }

    // === PUSTAKA BAWAAN NUSA v0.4 (DAFTAR, ALIRAN DATA, OS, CYBER & API) ===
    private boolean adalahFungsiBawaan(String nama) {
        return switch (nama) {
            case "_alir_cetak", "panjang", "tambah", "hapus", "gabung_teks",
                 "saring", "petakan", "urutkan", "balikkan", "kunci_kamus", "nilai_kamus", "punya_kunci", "hapus_kunci", "jadi_json", "urai_json",
                 "info_os", "waktu_sekarang", "baca_berkas", "tulis_berkas", "cek_berkas",
                 "jalankan_perintah", "cek_port", "sandi_sha256", "sandi_sha512",
                 "acak_token", "server_rute", "server_mulai" -> true;
            default -> false;
        };
    }

    private Object eksekusiFungsiBawaan(String nama, Object[] args) throws Exception {
        return switch (nama) {
            // --- MODUL DAFTAR & ALIRAN DATA (=>) ---
            case "_alir_cetak" -> {
                wajibArgumen("cetak", args, 1);
                System.out.println("[NUSA-OUT] " + formatTeks(args[0]));
                yield args[0];
            }
            case "panjang" -> {
                wajibArgumen(nama, args, 1);
                if (args[0] instanceof List<?> list) yield (double) list.size();
                if (args[0] instanceof Map<?, ?> map) yield (double) map.size();
                if (args[0] instanceof String s) yield (double) s.length();
                throw new RuntimeException("Error Nusa-VM: Fungsi 'panjang' hanya berlaku untuk daftar, kamus, atau teks!");
            }
            case "kunci_kamus" -> {
                wajibArgumen(nama, args, 1);
                yield new ArrayList<Object>(keKamus(args[0], nama).keySet());
            }
            case "nilai_kamus" -> {
                wajibArgumen(nama, args, 1);
                yield new ArrayList<Object>(keKamus(args[0], nama).values());
            }
            case "punya_kunci" -> {
                wajibArgumen(nama, args, 2);
                yield keKamus(args[0], nama).containsKey(formatTeks(args[1]));
            }
            case "hapus_kunci" -> {
                wajibArgumen(nama, args, 2);
                Map<String, Object> kamus = keKamus(args[0], nama);
                kamus.remove(formatTeks(args[1]));
                yield kamus;
            }
            case "jadi_json" -> {
                wajibArgumen(nama, args, 1);
                yield serialisasiJson(args[0]);
            }
            case "urai_json" -> {
                wajibArgumen(nama, args, 1);
                if (!(args[0] instanceof String teksJson)) throw new RuntimeException("Error Nusa-JSON: Fungsi 'urai_json' membutuhkan teks JSON!");
                yield new PenguraiJson(teksJson).urai();
            }
            case "tambah" -> {
                wajibArgumen(nama, args, 2);
                List<Object> daftar = keDaftar(args[0], nama);
                daftar.add(args[1]);
                yield daftar;
            }
            case "hapus" -> {
                wajibArgumen(nama, args, 2);
                List<Object> daftar = keDaftar(args[0], nama);
                int idx = (int) keAngka(args[1], nama);
                if (idx < 0 || idx >= daftar.size()) {
                    throw new RuntimeException("Error Nusa-VM: Indeks " + idx + " di luar batas daftar!");
                }
                daftar.remove(idx);
                yield daftar;
            }
            case "gabung_teks" -> {
                wajibArgumen(nama, args, 2);
                List<Object> daftar = keDaftar(args[0], nama);
                String pemisah = formatTeks(args[1]);
                yield daftar.stream().map(this::formatTeks).collect(Collectors.joining(pemisah));
            }
            case "saring" -> {
                wajibArgumen(nama, args, 3);
                List<Object> daftar = keDaftar(args[0], nama);
                String op = formatTeks(args[1]);
                Object pembanding = args[2];
                List<Object> hasil = new ArrayList<>();
                for (Object item : daftar) {
                    if (keBoolean(hitungOperasi(item, op, pembanding))) {
                        hasil.add(item);
                    }
                }
                yield hasil;
            }
            case "petakan" -> {
                wajibArgumen(nama, args, 3);
                List<Object> daftar = keDaftar(args[0], nama);
                String op = formatTeks(args[1]);
                Object nilai = args[2];
                List<Object> hasil = new ArrayList<>();
                for (Object item : daftar) {
                    hasil.add(hitungOperasi(item, op, nilai));
                }
                yield hasil;
            }
            case "urutkan" -> {
                wajibArgumen(nama, args, 1);
                List<Object> salinan = new ArrayList<>(keDaftar(args[0], nama));
                salinan.sort((a, b) -> {
                    if (a instanceof Double da && b instanceof Double db) return Double.compare(da, db);
                    return formatTeks(a).compareTo(formatTeks(b));
                });
                yield salinan;
            }
            case "balikkan" -> {
                wajibArgumen(nama, args, 1);
                List<Object> salinan = new ArrayList<>(keDaftar(args[0], nama));
                Collections.reverse(salinan);
                yield salinan;
            }

            // --- MODUL SISTEM OPERASI & BERKAS ---
            case "info_os" -> {
                wajibArgumen(nama, args, 0);
                yield System.getProperty("os.name") + " (" + System.getProperty("os.arch") + ") | User: " + System.getProperty("user.name");
            }
            case "waktu_sekarang" -> {
                wajibArgumen(nama, args, 0);
                yield LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            }
            case "baca_berkas" -> {
                wajibArgumen(nama, args, 1);
                Path lokasi = Path.of(formatTeks(args[0]));
                if (!Files.exists(lokasi)) {
                    throw new RuntimeException("Error Nusa-OS: Berkas '" + lokasi + "' tidak ditemukan!");
                }
                yield Files.readString(lokasi, StandardCharsets.UTF_8);
            }
            case "tulis_berkas" -> {
                wajibArgumen(nama, args, 2);
                Path lokasi = Path.of(formatTeks(args[0]));
                Files.writeString(lokasi, formatTeks(args[1]), StandardCharsets.UTF_8);
                yield true;
            }
            case "cek_berkas" -> {
                wajibArgumen(nama, args, 1);
                yield Files.exists(Path.of(formatTeks(args[0])));
            }
            case "jalankan_perintah" -> {
                wajibArgumen(nama, args, 1);
                String cmd = formatTeks(args[0]);
                boolean isWin = System.getProperty("os.name").toLowerCase().contains("win");
                ProcessBuilder pb = isWin
                        ? new ProcessBuilder("cmd.exe", "/c", cmd)
                        : new ProcessBuilder("sh", "-c", cmd);
                pb.redirectErrorStream(true);
                Process proses = pb.start();
                StringBuilder output = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(proses.getInputStream(), StandardCharsets.UTF_8))) {
                    String baris;
                    while ((baris = reader.readLine()) != null) {
                        output.append(baris).append("\n");
                    }
                }
                proses.waitFor();
                yield output.toString().trim();
            }

            // --- MODUL CYBERSECURITY & JARINGAN ---
            case "cek_port" -> {
                wajibArgumen(nama, args, 2);
                String host = formatTeks(args[0]);
                int port = (int) keAngka(args[1], nama);
                try (Socket soket = new Socket()) {
                    soket.connect(new InetSocketAddress(host, port), 250);
                    yield true;
                } catch (Exception e) {
                    yield false;
                }
            }
            case "sandi_sha256" -> {
                wajibArgumen(nama, args, 1);
                yield hitungHashHex("SHA-256", formatTeks(args[0]));
            }
            case "sandi_sha512" -> {
                wajibArgumen(nama, args, 1);
                yield hitungHashHex("SHA-512", formatTeks(args[0]));
            }
            case "acak_token" -> {
                wajibArgumen(nama, args, 1);
                int ukuranByte = (int) keAngka(args[0], nama);
                if (ukuranByte <= 0 || ukuranByte > 1024) {
                    throw new RuntimeException("Error Nusa-Cyber: Ukuran token harus antara 1 hingga 1024 byte!");
                }
                byte[] buf = new byte[ukuranByte];
                new SecureRandom().nextBytes(buf);
                yield bytesKeHex(buf);
            }

            // --- MODUL BACKEND HTTP SERVER / API ---
            case "server_rute" -> {
                wajibArgumen(nama, args, 3);
                String jalur = formatTeks(args[0]);
                String tipeKonten = formatTeks(args[1]);
                String isiRespon = formatTeks(args[2]);
                daftarRuteHttp.put(jalur, new RuteHttp(tipeKonten, isiRespon));
                System.out.println("[NUSA-SERVER] Rute terdaftar -> " + jalur + " (" + tipeKonten + ")");
                yield true;
            }
            case "server_mulai" -> {
                if (args.length != 1 && args.length != 3) {
                    throw new RuntimeException("Error Nusa-Server: 'server_mulai' butuh 1 argumen (port) atau 3 argumen (port, jalur, respon)");
                }
                int port = (int) keAngka(args[0], nama);
                if (args.length == 3) {
                    daftarRuteHttp.put(formatTeks(args[1]), new RuteHttp("application/json", formatTeks(args[2])));
                }
                if (!daftarRuteHttp.containsKey("/")) {
                    daftarRuteHttp.put("/", new RuteHttp("application/json", "{\"bahasa\":\"Nusa\",\"versi\":\"0.4\",\"status\":\"aktif\"}"));
                }

                HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
                for (Map.Entry<String, RuteHttp> entry : daftarRuteHttp.entrySet()) {
                    String jalur = entry.getKey();
                    RuteHttp rute = entry.getValue();
                    server.createContext(jalur, exchange -> {
                        String klien = exchange.getRemoteAddress().getAddress().getHostAddress();
                        String metode = exchange.getRequestMethod();
                        System.out.println("[NUSA-API] " + metode + " " + exchange.getRequestURI() + " <- " + klien);

                        byte[] responBytes = rute.isiRespon.getBytes(StandardCharsets.UTF_8);
                        exchange.getResponseHeaders().set("Content-Type", rute.tipeKonten + "; charset=utf-8");
                        exchange.getResponseHeaders().set("X-Powered-By", "Nusa-VM/0.4");
                        exchange.sendResponseHeaders(200, responBytes.length);
                        try (OutputStream os = exchange.getResponseBody()) {
                            os.write(responBytes);
                        }
                    });
                }

                server.start();
                System.out.println("====================================================");
                System.out.println(" [NUSA-SERVER v0.4] Aktif di http://localhost:" + port);
                System.out.println(" Tekan Ctrl + C di terminal untuk menghentikan server");
                System.out.println("====================================================");
                yield true;
            }

            default -> throw new RuntimeException("Error Nusa-VM: Fungsi bawaan tidak dikenal '" + nama + "'");
        };
    }

    private void wajibArgumen(String namaFn, Object[] args, int jumlahWajib) {
        if (args.length != jumlahWajib) {
            throw new RuntimeException("Error Nusa-VM: Fungsi '" + namaFn + "' membutuhkan " + jumlahWajib + " argumen, diterima " + args.length);
        }
    }

    private String hitungHashHex(String algoritma, String teks) throws Exception {
        MessageDigest md = MessageDigest.getInstance(algoritma);
        byte[] digest = md.digest(teks.getBytes(StandardCharsets.UTF_8));
        return bytesKeHex(digest);
    }

    private String bytesKeHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    // === MANAJEMEN MEMORI & OPERATOR ===
    private Object ambilVariabel(String nama) {
        for (BingkaiMemori bingkai : tumpukanBingkai) {
            if (bingkai.variabel.containsKey(nama)) {
                return bingkai.variabel.get(nama);
            }
        }
        throw new RuntimeException("Error Nusa-VM: Variabel '" + nama + "' belum dideklarasikan!");
    }

    private void perbaruiVariabel(String nama, Object nilaiBaru) {
        for (BingkaiMemori bingkai : tumpukanBingkai) {
            if (bingkai.variabel.containsKey(nama)) {
                if (bingkai.tetap.contains(nama)) {
                    throw new RuntimeException("Error Nusa-VM: Variabel tetap '" + nama + "' tidak boleh diubah nilainya!");
                }
                bingkai.variabel.put(nama, nilaiBaru);
                return;
            }
        }
        throw new RuntimeException("Error Nusa-VM: Variabel '" + nama + "' belum dideklarasikan!");
    }

    private void perbaruiElemenDaftar(String nama, int idx, Object nilaiBaru) {
        for (BingkaiMemori bingkai : tumpukanBingkai) {
            if (bingkai.variabel.containsKey(nama)) {
                if (bingkai.tetap.contains(nama)) {
                    throw new RuntimeException("Error Nusa-VM: Daftar tetap '" + nama + "' tidak boleh diubah elemennya!");
                }
                List<Object> daftar = keDaftar(bingkai.variabel.get(nama), nama);
                if (idx < 0 || idx >= daftar.size()) {
                    throw new RuntimeException("Error Nusa-VM: Indeks " + idx + " di luar batas daftar '" + nama + "'!");
                }
                daftar.set(idx, nilaiBaru);
                return;
            }
        }
        throw new RuntimeException("Error Nusa-VM: Variabel '" + nama + "' belum dideklarasikan!");
    }

    @SuppressWarnings("unchecked")
    private List<Object> keDaftar(Object obj, String konteks) {
        if (obj instanceof List<?> list) return (List<Object>) list;
        throw new RuntimeException("Error Nusa-VM: Operasi '" + konteks + "' hanya berlaku untuk daftar, bukan '" + formatTeks(obj) + "'");
    }

    private Object hitungOperasi(Object kiri, String op, Object kanan) {
        if (op.equals("+") && (kiri instanceof String || kanan instanceof String)) {
            return formatTeks(kiri) + formatTeks(kanan);
        }
        if (op.equals("==")) return Objects.equals(formatTeks(kiri), formatTeks(kanan));
        if (op.equals("!=")) return !Objects.equals(formatTeks(kiri), formatTeks(kanan));
        if (op.equals("dan")) return keBoolean(kiri) && keBoolean(kanan);
        if (op.equals("atau")) return keBoolean(kiri) || keBoolean(kanan);

        double a = keAngka(kiri, op);
        double b = keAngka(kanan, op);
        return switch (op) {
            case "+" -> a + b;
            case "-" -> a - b;
            case "*" -> a * b;
            case "/" -> {
                if (b == 0) throw new RuntimeException("Error Nusa-VM: Pembagian dengan nol tidak diizinkan!");
                yield a / b;
            }
            case "%" -> a % b;
            case ">" -> a > b;
            case "<" -> a < b;
            case ">=" -> a >= b;
            case "<=" -> a <= b;
            default -> throw new RuntimeException("Error Nusa-VM: Operator tidak dikenal '" + op + "'");
        };
    }

    private double keAngka(Object obj, String op) {
        if (obj instanceof Double d) return d;
        throw new RuntimeException("Error Nusa-VM: Operator/fungsi '" + op + "' membutuhkan angka, bukan '" + formatTeks(obj) + "'");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> keKamus(Object obj, String konteks) {
        if (obj instanceof Map<?, ?> map) return (Map<String, Object>) map;
        throw new RuntimeException("Error Nusa-VM: Operasi '" + konteks + "' hanya berlaku untuk kamus, bukan '" + formatTeks(obj) + "'");
    }

    private boolean keBoolean(Object obj) {
        if (obj instanceof Boolean b) return b;
        if (obj instanceof Double d) return d != 0;
        if (obj instanceof String s) return !s.isEmpty();
        if (obj instanceof List<?> l) return !l.isEmpty();
        if (obj instanceof Map<?, ?> m) return !m.isEmpty();
        return false;
    }

    private String formatTeks(Object obj) {
        if (obj == null) return "kosong";
        if (obj instanceof Boolean b) return b ? "benar" : "salah";
        if (obj instanceof List<?> list) return "[" + list.stream().map(this::formatTeks).collect(Collectors.joining(", ")) + "]";
        if (obj instanceof Map<?, ?> map) {
            List<String> entri = new ArrayList<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                Object val = e.getValue();
                entri.add("\"" + e.getKey() + "\": " + ((val instanceof String s) ? "\"" + s + "\"" : formatTeks(val)));
            }
            return "{" + String.join(", ", entri) + "}";
        }
        if (obj instanceof Double d) {
            if (d == Math.floor(d) && !Double.isInfinite(d)) return String.valueOf(d.longValue());
            return String.valueOf(d);
        }
        return String.valueOf(obj);
    }

    private String serialisasiJson(Object obj) {
        if (obj == null) return "null";
        if (obj instanceof Boolean b) return b ? "true" : "false";
        if (obj instanceof Double d) return (d == Math.floor(d) && !Double.isInfinite(d)) ? String.valueOf(d.longValue()) : String.valueOf(d);
        if (obj instanceof String s) return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
        if (obj instanceof List<?> list) return "[" + list.stream().map(this::serialisasiJson).collect(Collectors.joining(", ")) + "]";
        if (obj instanceof Map<?, ?> map) {
            List<String> entri = new ArrayList<>();
            for (Map.Entry<?, ?> e : map.entrySet()) entri.add(serialisasiJson(String.valueOf(e.getKey())) + ": " + serialisasiJson(e.getValue()));
            return "{" + String.join(", ", entri) + "}";
        }
        return serialisasiJson(String.valueOf(obj));
    }

    private static class PenguraiJson {
        private final String src;
        private int pos = 0;
        PenguraiJson(String src) { this.src = src; }
        Object urai() {
            lewatiSpasi();
            Object hasil = bacaNilai();
            lewatiSpasi();
            if (pos < src.length()) throw new RuntimeException("Error Nusa-JSON: Karakter sisa tidak valid di posisi " + pos);
            return hasil;
        }
        private Object bacaNilai() {
            lewatiSpasi();
            if (pos >= src.length()) throw new RuntimeException("Error Nusa-JSON: Akhir teks JSON tidak terduga");
            char c = src.charAt(pos);
            if (c == '{') return bacaObjek();
            if (c == '[') return bacaArray();
            if (c == '"') return bacaString();
            if (c == 't' && src.startsWith("true", pos)) { pos += 4; return true; }
            if (c == 'f' && src.startsWith("false", pos)) { pos += 5; return false; }
            if (c == 'n' && src.startsWith("null", pos)) { pos += 4; return null; }
            if (c == '-' || Character.isDigit(c)) return bacaAngka();
            throw new RuntimeException("Error Nusa-JSON: Token tidak valid '" + c + "'");
        }
        private Map<String, Object> bacaObjek() {
            pos++;
            Map<String, Object> map = new LinkedHashMap<>();
            lewatiSpasi();
            if (pos < src.length() && src.charAt(pos) == '}') { pos++; return map; }
            while (true) {
                lewatiSpasi();
                if (pos >= src.length() || src.charAt(pos) != '"') throw new RuntimeException("Error Nusa-JSON: Diharapkan kunci string");
                String kunci = bacaString();
                lewatiSpasi();
                if (pos >= src.length() || src.charAt(pos) != ':') throw new RuntimeException("Error Nusa-JSON: Diharapkan ':'");
                pos++;
                map.put(kunci, bacaNilai());
                lewatiSpasi();
                if (pos < src.length() && src.charAt(pos) == ',') pos++;
                else if (pos < src.length() && src.charAt(pos) == '}') { pos++; break; }
                else throw new RuntimeException("Error Nusa-JSON: Diharapkan ',' atau '}'");
            }
            return map;
        }
        private List<Object> bacaArray() {
            pos++;
            List<Object> list = new ArrayList<>();
            lewatiSpasi();
            if (pos < src.length() && src.charAt(pos) == ']') { pos++; return list; }
            while (true) {
                list.add(bacaNilai());
                lewatiSpasi();
                if (pos < src.length() && src.charAt(pos) == ',') pos++;
                else if (pos < src.length() && src.charAt(pos) == ']') { pos++; break; }
                else throw new RuntimeException("Error Nusa-JSON: Diharapkan ',' atau ']'");
            }
            return list;
        }
        private String bacaString() {
            pos++;
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\' && pos < src.length()) {
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"' -> sb.append('"'); case '\\' -> sb.append('\\'); case '/' -> sb.append('/');
                        case 'b' -> sb.append('\b'); case 'f' -> sb.append('\f'); case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r'); case 't' -> sb.append('\t'); default -> sb.append(esc);
                    }
                } else sb.append(c);
            }
            throw new RuntimeException("Error Nusa-JSON: String JSON belum ditutup");
        }
        private Double bacaAngka() {
            int awal = pos;
            if (src.charAt(pos) == '-') pos++;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
            if (pos < src.length() && src.charAt(pos) == '.') { pos++; while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++; }
            return Double.parseDouble(src.substring(awal, pos));
        }
        private void lewatiSpasi() {
            while (pos < src.length() && (src.charAt(pos) == ' ' || src.charAt(pos) == '\t' || src.charAt(pos) == '\n' || src.charAt(pos) == '\r')) pos++;
        }
    }

    private int bacaInt(byte[] buf, int pos) {
        return ((buf[pos] & 0xFF) << 24)
             | ((buf[pos + 1] & 0xFF) << 16)
             | ((buf[pos + 2] & 0xFF) << 8)
             | (buf[pos + 3] & 0xFF);
    }

    private double bacaDouble(byte[] buf, int pos) {
        long bits = 0;
        for (int i = 0; i < 8; i++) {
            bits = (bits << 8) | (buf[pos + i] & 0xFF);
        }
        return Double.longBitsToDouble(bits);
    }

    private void wajibDalamBenteng() {
        if (!dalamZonaBenteng) {
            throw new RuntimeException("Pelanggaran Keamanan: Instruksi sandi ilegal di luar blok @benteng!");
        }
    }

    private String keHexPendek(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(String.format("%02x", bytes[i]));
        return sb + "... (256-bit)";
    }
}
