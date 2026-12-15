package nusa;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public abstract class ASTNode {
    public abstract void cetakPohon(String indentasi);

    // === EKSPRESI ===
    public interface Expr {
        String ringkas();
    }

    public static class LiteralExpr implements Expr {
        public final Object nilai;
        public LiteralExpr(Object nilai) { this.nilai = nilai; }

        @Override
        public String ringkas() {
            if (nilai == null) return "kosong";
            if (nilai instanceof String s) return "\"" + s + "\"";
            if (nilai instanceof Boolean b) return b ? "benar" : "salah";
            return String.valueOf(nilai);
        }
    }

    public static class VariabelExpr implements Expr {
        public final String nama;
        public VariabelExpr(String nama) { this.nama = nama; }

        @Override
        public String ringkas() { return nama; }
    }

    public static class DaftarExpr implements Expr {
        public final List<Expr> elemen;
        public DaftarExpr(List<Expr> elemen) { this.elemen = elemen; }

        @Override
        public String ringkas() {
            return "[" + elemen.stream().map(Expr::ringkas).collect(Collectors.joining(", ")) + "]";
        }
    }

    public static class KamusExpr implements Expr {
        public final List<Expr> kunciList;
        public final List<Expr> nilaiList;

        public KamusExpr(List<Expr> kunciList, List<Expr> nilaiList) {
            this.kunciList = kunciList;
            this.nilaiList = nilaiList;
        }

        @Override
        public String ringkas() {
            List<String> pasangan = new ArrayList<>();
            for (int i = 0; i < kunciList.size(); i++) {
                pasangan.add(kunciList.get(i).ringkas() + ": " + nilaiList.get(i).ringkas());
            }
            return "{" + String.join(", ", pasangan) + "}";
        }
    }

    public static class AksesIndeksExpr implements Expr {
        public final Expr target;
        public final Expr indeks;

        public AksesIndeksExpr(Expr target, Expr indeks) {
            this.target = target;
            this.indeks = indeks;
        }

        @Override
        public String ringkas() {
            return target.ringkas() + "[" + indeks.ringkas() + "]";
        }
    }

    public static class BinerExpr implements Expr {
        public final Expr kiri;
        public final String operator;
        public final Expr kanan;

        public BinerExpr(Expr kiri, String operator, Expr kanan) {
            this.kiri = kiri;
            this.operator = operator;
            this.kanan = kanan;
        }

        @Override
        public String ringkas() {
            return "(" + kiri.ringkas() + " " + operator + " " + kanan.ringkas() + ")";
        }
    }

    public static class PanggilFungsiExpr implements Expr {
        public final String nama;
        public final List<Expr> argumen;

        public PanggilFungsiExpr(String nama, List<Expr> argumen) {
            this.nama = nama;
            this.argumen = argumen;
        }

        @Override
        public String ringkas() {
            String args = argumen.stream().map(Expr::ringkas).collect(Collectors.joining(", "));
            return nama + "(" + args + ")";
        }
    }

    public static class AlirDataExpr implements Expr {
        public final Expr sumber;
        public final String namaTujuan;
        public final List<Expr> argumenTambahan;

        public AlirDataExpr(Expr sumber, String namaTujuan, List<Expr> argumenTambahan) {
            this.sumber = sumber;
            this.namaTujuan = namaTujuan;
            this.argumenTambahan = argumenTambahan;
        }

        @Override
        public String ringkas() {
            String extra = argumenTambahan.isEmpty()
                    ? ""
                    : "(" + argumenTambahan.stream().map(Expr::ringkas).collect(Collectors.joining(", ")) + ")";
            return "(" + sumber.ringkas() + " => " + namaTujuan + extra + ")";
        }
    }

    // === PERNYATAAN (STATEMENTS) ===
    public static class ProgramNode extends ASTNode {
        public final List<FungsiNode> daftarFungsi = new ArrayList<>();
        public final List<ASTNode> daftarPernyataan = new ArrayList<>();

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "PROGRAM_NUSA v1.1 (<nusa> ... </nusa>)");
            for (FungsiNode fn : daftarFungsi) {
                fn.cetakPohon(indentasi + "  ├── ");
            }
            for (ASTNode node : daftarPernyataan) {
                node.cetakPohon(indentasi + "  ├── ");
            }
        }
    }

    public static class DeklarasiNode extends ASTNode {
        public final String sifat;
        public final String nama;
        public final Expr nilai;

        public DeklarasiNode(String sifat, String nama, Expr nilai) {
            this.sifat = sifat;
            this.nama = nama;
            this.nilai = nilai;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "DEKLARASI [" + sifat.toUpperCase() + "] " + nama + " = " + nilai.ringkas());
        }
    }

    public static class UbahNilaiNode extends ASTNode {
        public final String nama;
        public final Expr nilai;

        public UbahNilaiNode(String nama, Expr nilai) {
            this.nama = nama;
            this.nilai = nilai;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "UBAH_NILAI " + nama + " = " + nilai.ringkas());
        }
    }

    public static class UbahIndeksNode extends ASTNode {
        public final Expr target;
        public final Expr indeks;
        public final Expr nilai;
        public UbahIndeksNode(Expr target, Expr indeks, Expr nilai) { this.target = target; this.indeks = indeks; this.nilai = nilai; }
        @Override public void cetakPohon(String indentasi) { System.out.println(indentasi + "UBAH_INDEKS " + target.ringkas() + "[" + indeks.ringkas() + "] = " + nilai.ringkas()); }
    }

    public static class CetakNode extends ASTNode {
        public final Expr ekspresi;

        public CetakNode(Expr ekspresi) {
            this.ekspresi = ekspresi;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "CETAK -> " + ekspresi.ringkas());
        }
    }

    public static class JikaNode extends ASTNode {
        public final Expr kondisi;
        public final List<ASTNode> blokJika;
        public final List<ASTNode> blokLainnya;

        public JikaNode(Expr kondisi, List<ASTNode> blokJika, List<ASTNode> blokLainnya) {
            this.kondisi = kondisi;
            this.blokJika = blokJika;
            this.blokLainnya = blokLainnya;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "JIKA (" + kondisi.ringkas() + ")");
            for (ASTNode n : blokJika) n.cetakPohon(indentasi + "  │   ├── ");
            if (blokLainnya != null && !blokLainnya.isEmpty()) {
                System.out.println(indentasi + "  └── LAINNYA");
                for (ASTNode n : blokLainnya) n.cetakPohon(indentasi + "      ├── ");
            }
        }
    }

    public static class UlangKondisiNode extends ASTNode {
        public final Expr kondisi;
        public final List<ASTNode> blok;

        public UlangKondisiNode(Expr kondisi, List<ASTNode> blok) {
            this.kondisi = kondisi;
            this.blok = blok;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "ULANG_SELAMA (" + kondisi.ringkas() + ")");
            for (ASTNode n : blok) n.cetakPohon(indentasi + "  │   ├── ");
        }
    }

    public static class UlangKaliNode extends ASTNode {
        public final Expr jumlah;
        public final List<ASTNode> blok;

        public UlangKaliNode(Expr jumlah, List<ASTNode> blok) {
            this.jumlah = jumlah;
            this.blok = blok;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "ULANG " + jumlah.ringkas() + " KALI");
            for (ASTNode n : blok) n.cetakPohon(indentasi + "  │   ├── ");
        }
    }

    public static class FungsiNode extends ASTNode {
        public final String nama;
        public final List<String> parameter;
        public final List<ASTNode> blok;

        public FungsiNode(String nama, List<String> parameter, List<ASTNode> blok) {
            this.nama = nama;
            this.parameter = parameter;
            this.blok = blok;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "FUNGSI " + nama + "(" + String.join(", ", parameter) + ")");
            for (ASTNode n : blok) n.cetakPohon(indentasi + "  │   ├── ");
        }
    }

    public static class BalasNode extends ASTNode {
        public final Expr nilai;

        public BalasNode(Expr nilai) {
            this.nilai = nilai;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "BALAS -> " + (nilai != null ? nilai.ringkas() : "kosong"));
        }
    }

    public static class ImporNode extends ASTNode {
        public final String jalurBerkas;

        public ImporNode(String jalurBerkas) {
            this.jalurBerkas = jalurBerkas;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "IMPOR \"" + jalurBerkas + "\"");
        }
    }

    public static class CobaTangkapNode extends ASTNode {
        public final List<ASTNode> blokCoba;
        public final String variabelGalat;
        public final List<ASTNode> blokTangkap;

        public CobaTangkapNode(List<ASTNode> blokCoba, String variabelGalat, List<ASTNode> blokTangkap) {
            this.blokCoba = blokCoba;
            this.variabelGalat = variabelGalat;
            this.blokTangkap = blokTangkap;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "COBA");
            for (ASTNode n : blokCoba) n.cetakPohon(indentasi + "  |   +-- ");
            System.out.println(indentasi + "  +-- TANGKAP (" + variabelGalat + ")");
            for (ASTNode n : blokTangkap) n.cetakPohon(indentasi + "      +-- ");
        }
    }

    public static class EkspresiStmtNode extends ASTNode {
        public final Expr ekspresi;

        public EkspresiStmtNode(Expr ekspresi) {
            this.ekspresi = ekspresi;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "EKSPRESI -> " + ekspresi.ringkas());
        }
    }

    // === NODE ZONA BENTENG ===
    public static class BentengNode extends ASTNode {
        public final String konfigurasi;
        public final List<ASTNode> isiKeamanan = new ArrayList<>();

        public BentengNode(String konfigurasi) {
            this.konfigurasi = konfigurasi;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "ZONA_BENTENG (@benteng: " + konfigurasi + ")");
            for (ASTNode node : isiKeamanan) {
                node.cetakPohon(indentasi + "  │   ├── ");
            }
        }
    }

    public static class IkatSekaliNode extends ASTNode {
        public final String variabel;
        public final String sumber;

        public IkatSekaliNode(String variabel, String sumber) {
            this.variabel = variabel;
            this.sumber = sumber;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "IKAT_SEKALI (::) " + variabel + " <- " + sumber);
        }
    }

    public static class AlirSandiNode extends ASTNode {
        public final String target;
        public final List<String> jalurSandi;

        public AlirSandiNode(String target, List<String> jalurSandi) {
            this.target = target;
            this.jalurSandi = jalurSandi;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "ALIR_SANDI (~>) " + target + " = " + String.join(" ~> ", jalurSandi));
        }
    }

    public static class MusnahNode extends ASTNode {
        public final String variabel;

        public MusnahNode(String variabel) {
            this.variabel = variabel;
        }

        @Override
        public void cetakPohon(String indentasi) {
            System.out.println(indentasi + "MUSNAH_RAM (!~) " + variabel);
        }
    }
}
