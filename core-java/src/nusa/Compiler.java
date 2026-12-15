package nusa;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;

public class Compiler {
    private int penghitungLoop = 0;

    private static class PenulisBytecode {
        private final List<Byte> buffer = new ArrayList<>();
        private final Map<OpCode, Byte> opMap;

        PenulisBytecode(Map<OpCode, Byte> opMap) {
            this.opMap = opMap;
        }

        void tulisOp(OpCode op) {
            buffer.add(opMap.get(op));
        }

        void tulisByte(int b) {
            buffer.add((byte) b);
        }

        void tulisInt(int v) {
            buffer.add((byte) (v >> 24));
            buffer.add((byte) (v >> 16));
            buffer.add((byte) (v >> 8));
            buffer.add((byte) v);
        }

        void tulisDouble(double d) {
            long bits = Double.doubleToLongBits(d);
            for (int i = 56; i >= 0; i -= 8) {
                buffer.add((byte) (bits >> i));
            }
        }

        void tulisUTF(String s) {
            byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
            tulisInt(bytes.length);
            for (byte b : bytes) buffer.add(b);
        }

        int posisiSekarang() {
            return buffer.size();
        }

        int tulisLompat(OpCode op) {
            tulisOp(op);
            int posisiAlamat = buffer.size();
            tulisInt(0);
            return posisiAlamat;
        }

        void tambalLompat(int posisiAlamat) {
            int target = buffer.size();
            buffer.set(posisiAlamat, (byte) (target >> 24));
            buffer.set(posisiAlamat + 1, (byte) (target >> 16));
            buffer.set(posisiAlamat + 2, (byte) (target >> 8));
            buffer.set(posisiAlamat + 3, (byte) target);
        }

        byte[] keArray() {
            byte[] hasil = new byte[buffer.size()];
            for (int i = 0; i < buffer.size(); i++) hasil[i] = buffer.get(i);
            return hasil;
        }
    }

    public void rakitKeNusx(ASTNode.ProgramNode program, String fileTujuan) throws Exception {
        SecureRandom acak = new SecureRandom();
        byte[] kunciSesi = new byte[16];
        acak.nextBytes(kunciSesi);

        List<Byte> kandidatByte = new ArrayList<>();
        for (int i = 1; i <= 250; i++) kandidatByte.add((byte) i);
        Collections.shuffle(kandidatByte, acak);

        Map<OpCode, Byte> petaOpcodeAcak = new EnumMap<>(OpCode.class);
        OpCode[] semuaOp = OpCode.values();
        for (int i = 0; i < semuaOp.length; i++) {
            petaOpcodeAcak.put(semuaOp[i], kandidatByte.get(i));
        }

        ByteArrayOutputStream baosTabel = new ByteArrayOutputStream();
        DataOutputStream dosTabel = new DataOutputStream(baosTabel);
        dosTabel.writeByte(semuaOp.length);
        for (OpCode op : semuaOp) {
            dosTabel.writeByte(petaOpcodeAcak.get(op));
            dosTabel.writeByte(op.ordinal());
        }
        byte[] tabelTerenkripsi = prosesSandi(baosTabel.toByteArray(), kunciSesi);

        ByteArrayOutputStream baosFungsi = new ByteArrayOutputStream();
        DataOutputStream dosFungsi = new DataOutputStream(baosFungsi);
        dosFungsi.writeInt(program.daftarFungsi.size());

        for (ASTNode.FungsiNode fn : program.daftarFungsi) {
            dosFungsi.writeUTF(fn.nama);
            dosFungsi.writeInt(fn.parameter.size());
            for (String p : fn.parameter) dosFungsi.writeUTF(p);

            PenulisBytecode pbFungsi = new PenulisBytecode(petaOpcodeAcak);
            for (ASTNode stmt : fn.blok) {
                kompilasiNode(stmt, pbFungsi);
            }
            pbFungsi.tulisOp(OpCode.MUAT_KONSTANTA);
            pbFungsi.tulisByte(0);
            pbFungsi.tulisOp(OpCode.BALAS);

            byte[] kodeFungsi = pbFungsi.keArray();
            dosFungsi.writeInt(kodeFungsi.length);
            dosFungsi.write(kodeFungsi);
        }
        byte[] fungsiTerenkripsi = prosesSandi(baosFungsi.toByteArray(), kunciSesi);

        PenulisBytecode pbUtama = new PenulisBytecode(petaOpcodeAcak);
        for (ASTNode node : program.daftarPernyataan) {
            kompilasiNode(node, pbUtama);
        }
        pbUtama.tulisOp(OpCode.SELESAI);
        byte[] payloadTerenkripsi = prosesSandi(pbUtama.keArray(), kunciSesi);

        ByteArrayOutputStream fileAkhir = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(fileAkhir);

        out.writeBytes("NUSX");
        out.writeByte(4); // Format v0.4
        out.write(kunciSesi);
        out.writeInt(tabelTerenkripsi.length);
        out.write(tabelTerenkripsi);
        out.writeInt(fungsiTerenkripsi.length);
        out.write(fungsiTerenkripsi);
        out.writeInt(payloadTerenkripsi.length);
        out.write(payloadTerenkripsi);

        Files.write(Path.of(fileTujuan), fileAkhir.toByteArray());
    }

    private void kompilasiNode(ASTNode node, PenulisBytecode out) {
        if (node instanceof ASTNode.DeklarasiNode dek) {
            kompilasiEkspresi(dek.nilai, out);
            out.tulisOp(dek.sifat.equals("tetap") ? OpCode.SIMPAN_TETAP : OpCode.SIMPAN_UBAH);
            out.tulisUTF(dek.nama);
        } else if (node instanceof ASTNode.UbahNilaiNode ubah) {
            kompilasiEkspresi(ubah.nilai, out);
            out.tulisOp(OpCode.UBAH_NILAI);
            out.tulisUTF(ubah.nama);
        } else if (node instanceof ASTNode.UbahIndeksNode ubahIdx) {
            kompilasiEkspresi(ubahIdx.indeks, out);
            kompilasiEkspresi(ubahIdx.nilai, out);
            out.tulisOp(OpCode.UBAH_INDEKS);
            out.tulisUTF(ubahIdx.nama);
        } else if (node instanceof ASTNode.CetakNode cetak) {
            kompilasiEkspresi(cetak.ekspresi, out);
            out.tulisOp(OpCode.CETAK);
        } else if (node instanceof ASTNode.JikaNode jika) {
            kompilasiEkspresi(jika.kondisi, out);
            int lompatJikaSalah = out.tulisLompat(OpCode.LOMPAT_JIKA_SALAH);

            for (ASTNode stmt : jika.blokJika) kompilasiNode(stmt, out);

            if (jika.blokLainnya != null && !jika.blokLainnya.isEmpty()) {
                int lompatSelesai = out.tulisLompat(OpCode.LOMPAT);
                out.tambalLompat(lompatJikaSalah);
                for (ASTNode stmt : jika.blokLainnya) kompilasiNode(stmt, out);
                out.tambalLompat(lompatSelesai);
            } else {
                out.tambalLompat(lompatJikaSalah);
            }
        } else if (node instanceof ASTNode.UlangKondisiNode ulang) {
            int awalLoop = out.posisiSekarang();
            kompilasiEkspresi(ulang.kondisi, out);
            int keluarLoop = out.tulisLompat(OpCode.LOMPAT_JIKA_SALAH);

            for (ASTNode stmt : ulang.blok) kompilasiNode(stmt, out);

            out.tulisOp(OpCode.LOMPAT);
            out.tulisInt(awalLoop);
            out.tambalLompat(keluarLoop);
        } else if (node instanceof ASTNode.UlangKaliNode ulangKali) {
            String varInternal = "__ulang_" + (penghitungLoop++);
            out.tulisOp(OpCode.MUAT_KONSTANTA);
            out.tulisByte(1);
            out.tulisDouble(0.0);
            out.tulisOp(OpCode.SIMPAN_UBAH);
            out.tulisUTF(varInternal);

            int awalLoop = out.posisiSekarang();
            out.tulisOp(OpCode.MUAT_VAR);
            out.tulisUTF(varInternal);
            kompilasiEkspresi(ulangKali.jumlah, out);
            out.tulisOp(OpCode.OPERASI);
            out.tulisUTF("<");
            int keluarLoop = out.tulisLompat(OpCode.LOMPAT_JIKA_SALAH);

            for (ASTNode stmt : ulangKali.blok) kompilasiNode(stmt, out);

            out.tulisOp(OpCode.MUAT_VAR);
            out.tulisUTF(varInternal);
            out.tulisOp(OpCode.MUAT_KONSTANTA);
            out.tulisByte(1);
            out.tulisDouble(1.0);
            out.tulisOp(OpCode.OPERASI);
            out.tulisUTF("+");
            out.tulisOp(OpCode.UBAH_NILAI);
            out.tulisUTF(varInternal);

            out.tulisOp(OpCode.LOMPAT);
            out.tulisInt(awalLoop);
            out.tambalLompat(keluarLoop);
        } else if (node instanceof ASTNode.BalasNode balas) {
            if (balas.nilai != null) {
                kompilasiEkspresi(balas.nilai, out);
            } else {
                out.tulisOp(OpCode.MUAT_KONSTANTA);
                out.tulisByte(0);
            }
            out.tulisOp(OpCode.BALAS);
        } else if (node instanceof ASTNode.EkspresiStmtNode exprStmt) {
            kompilasiEkspresi(exprStmt.ekspresi, out);
            out.tulisOp(OpCode.BUANG_PUNCAK);
        } else if (node instanceof ASTNode.BentengNode benteng) {
            out.tulisOp(OpCode.MASUK_BENTENG);
            out.tulisUTF(benteng.konfigurasi);

            for (ASTNode anak : benteng.isiKeamanan) {
                if (anak instanceof ASTNode.IkatSekaliNode ikat) {
                    out.tulisOp(OpCode.IKAT_SEKALI);
                    out.tulisUTF(ikat.variabel);
                    out.tulisUTF(ikat.sumber);
                } else if (anak instanceof ASTNode.AlirSandiNode alir) {
                    out.tulisOp(OpCode.ALIR_SANDI);
                    out.tulisUTF(alir.target);
                    out.tulisInt(alir.jalurSandi.size());
                    for (String langkah : alir.jalurSandi) out.tulisUTF(langkah);
                } else if (anak instanceof ASTNode.MusnahNode musnah) {
                    out.tulisOp(OpCode.MUSNAH_RAM);
                    out.tulisUTF(musnah.variabel);
                }
            }
            out.tulisOp(OpCode.KELUAR_BENTENG);
        }
    }

    private void kompilasiEkspresi(ASTNode.Expr expr, PenulisBytecode out) {
        if (expr instanceof ASTNode.LiteralExpr lit) {
            out.tulisOp(OpCode.MUAT_KONSTANTA);
            if (lit.nilai instanceof Double d) {
                out.tulisByte(1);
                out.tulisDouble(d);
            } else if (lit.nilai instanceof String s) {
                out.tulisByte(2);
                out.tulisUTF(s);
            } else if (lit.nilai instanceof Boolean b) {
                out.tulisByte(3);
                out.tulisByte(b ? 1 : 0);
            } else {
                out.tulisByte(0);
            }
        } else if (expr instanceof ASTNode.VariabelExpr var) {
            out.tulisOp(OpCode.MUAT_VAR);
            out.tulisUTF(var.nama);
        } else if (expr instanceof ASTNode.DaftarExpr daftar) {
            for (ASTNode.Expr el : daftar.elemen) {
                kompilasiEkspresi(el, out);
            }
            out.tulisOp(OpCode.BUAT_DAFTAR);
            out.tulisInt(daftar.elemen.size());
        } else if (expr instanceof ASTNode.AksesIndeksExpr akses) {
            kompilasiEkspresi(akses.target, out);
            kompilasiEkspresi(akses.indeks, out);
            out.tulisOp(OpCode.AKSES_INDEKS);
        } else if (expr instanceof ASTNode.BinerExpr bin) {
            kompilasiEkspresi(bin.kiri, out);
            kompilasiEkspresi(bin.kanan, out);
            out.tulisOp(OpCode.OPERASI);
            out.tulisUTF(bin.operator);
        } else if (expr instanceof ASTNode.PanggilFungsiExpr fn) {
            for (ASTNode.Expr arg : fn.argumen) {
                kompilasiEkspresi(arg, out);
            }
            out.tulisOp(OpCode.PANGGIL_FUNGSI);
            out.tulisUTF(fn.nama);
            out.tulisInt(fn.argumen.size());
        } else if (expr instanceof ASTNode.AlirDataExpr alir) {
            kompilasiEkspresi(alir.sumber, out);
            for (ASTNode.Expr arg : alir.argumenTambahan) {
                kompilasiEkspresi(arg, out);
            }
            String target = alir.namaTujuan.equals("cetak") ? "_alir_cetak" : alir.namaTujuan;
            out.tulisOp(OpCode.PANGGIL_FUNGSI);
            out.tulisUTF(target);
            out.tulisInt(1 + alir.argumenTambahan.size());
        }
    }

    public static byte[] prosesSandi(byte[] data, byte[] kunci) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        byte[] hasil = new byte[data.length];
        byte[] aliranKunci = new byte[0];
        int blok = 0;

        for (int i = 0; i < data.length; i++) {
            if (i % 32 == 0) {
                sha.reset();
                sha.update(kunci);
                sha.update((byte) (blok >> 24));
                sha.update((byte) (blok >> 16));
                sha.update((byte) (blok >> 8));
                sha.update((byte) blok);
                aliranKunci = sha.digest();
                blok++;
            }
            hasil[i] = (byte) (data[i] ^ aliranKunci[i % 32]);
        }
        return hasil;
    }
}
