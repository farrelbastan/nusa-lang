package nusa;

import java.util.ArrayList;
import java.util.List;

public class Parser {
    private final List<Token> tokens;
    private int indeks = 0;

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    public ASTNode.ProgramNode uraiProgram() {
        ASTNode.ProgramNode program = new ASTNode.ProgramNode();

        if (!cocok(TokenType.TAG_BUKA_NUSA)) {
            throw new RuntimeException("Error Sintaks Nusa [Baris " + saatIni().baris + "]: File wajib diawali dengan tag <nusa>");
        }

        while (!cek(TokenType.TAG_TUTUP_NUSA) && !selesai()) {
            if (cek(TokenType.FUNGSI)) {
                program.daftarFungsi.add(uraiFungsi());
            } else {
                program.daftarPernyataan.add(uraiPernyataan());
            }
        }

        if (!cocok(TokenType.TAG_TUTUP_NUSA)) {
            throw new RuntimeException("Error Sintaks Nusa [Baris " + saatIni().baris + "]: File wajib ditutup dengan tag </nusa>");
        }

        return program;
    }

    private ASTNode.FungsiNode uraiFungsi() {
        wajib(TokenType.FUNGSI, "Diharapkan kata kunci 'fungsi'");
        Token nama = wajib(TokenType.IDENTITAS, "Diharapkan nama fungsi setelah 'fungsi'");
        wajib(TokenType.KURUNG_BUKA, "Diharapkan '(' setelah nama fungsi");

        List<String> parameter = new ArrayList<>();
        if (!cek(TokenType.KURUNG_TUTUP)) {
            do {
                Token param = wajib(TokenType.IDENTITAS, "Diharapkan nama parameter fungsi");
                parameter.add(param.nilai);
            } while (cocok(TokenType.KOMA));
        }
        wajib(TokenType.KURUNG_TUTUP, "Diharapkan ')' setelah daftar parameter");

        List<ASTNode> blok = uraiBlok();
        return new ASTNode.FungsiNode(nama.nilai, parameter, blok);
    }

    private List<ASTNode> uraiBlok() {
        wajib(TokenType.KURUNG_KURAWAL_BUKA, "Diharapkan '{' untuk memulai blok kode");
        List<ASTNode> daftar = new ArrayList<>();
        while (!cek(TokenType.KURUNG_KURAWAL_TUTUP) && !selesai()) {
            daftar.add(uraiPernyataan());
        }
        wajib(TokenType.KURUNG_KURAWAL_TUTUP, "Diharapkan '}' untuk menutup blok kode");
        return daftar;
    }

    private ASTNode uraiPernyataan() {
        if (cocok(TokenType.TETAP, TokenType.UBAH)) {
            String sifat = sebelumnya().nilai;
            Token nama = wajib(TokenType.IDENTITAS, "Diharapkan nama variabel setelah '" + sifat + "'");
            wajib(TokenType.SAMA_DENGAN, "Diharapkan tanda '=' setelah nama variabel");
            ASTNode.Expr nilai = uraiEkspresi();
            return new ASTNode.DeklarasiNode(sifat, nama.nilai, nilai);
        }

        if (cocok(TokenType.JIKA)) {
            wajib(TokenType.KURUNG_BUKA, "Diharapkan '(' setelah 'jika'");
            ASTNode.Expr kondisi = uraiEkspresi();
            wajib(TokenType.KURUNG_TUTUP, "Diharapkan ')' setelah kondisi 'jika'");
            List<ASTNode> blokJika = uraiBlok();

            List<ASTNode> blokLainnya = null;
            if (cocok(TokenType.LAINNYA)) {
                if (cek(TokenType.JIKA)) {
                    blokLainnya = List.of(uraiPernyataan());
                } else {
                    blokLainnya = uraiBlok();
                }
            }
            return new ASTNode.JikaNode(kondisi, blokJika, blokLainnya);
        }

        if (cocok(TokenType.ULANG)) {
            if (cocok(TokenType.KURUNG_BUKA)) {
                ASTNode.Expr kondisi = uraiEkspresi();
                wajib(TokenType.KURUNG_TUTUP, "Diharapkan ')' setelah kondisi 'ulang'");
                List<ASTNode> blok = uraiBlok();
                return new ASTNode.UlangKondisiNode(kondisi, blok);
            } else {
                ASTNode.Expr jumlah = uraiEkspresi();
                wajib(TokenType.KALI_KATA, "Diharapkan kata kunci 'kali' setelah jumlah perulangan (contoh: ulang 5 kali)");
                List<ASTNode> blok = uraiBlok();
                return new ASTNode.UlangKaliNode(jumlah, blok);
            }
        }

        if (cocok(TokenType.BALAS)) {
            if (cek(TokenType.KURUNG_KURAWAL_TUTUP) || cek(TokenType.TAG_TUTUP_NUSA)) {
                return new ASTNode.BalasNode(null);
            }
            return new ASTNode.BalasNode(uraiEkspresi());
        }

        if (cocok(TokenType.CETAK)) {
            return new ASTNode.CetakNode(uraiEkspresi());
        }

        if (cocok(TokenType.BENTENG)) {
            wajib(TokenType.KURUNG_BUKA, "Diharapkan '(' setelah @benteng");
            StringBuilder config = new StringBuilder();
            while (!cek(TokenType.KURUNG_TUTUP) && !selesai()) {
                config.append(maju().nilai).append(" ");
            }
            wajib(TokenType.KURUNG_TUTUP, "Diharapkan ')' untuk menutup konfigurasi @benteng");
            wajib(TokenType.KURUNG_KURAWAL_BUKA, "Diharapkan '{' untuk memulai blok @benteng");

            ASTNode.BentengNode benteng = new ASTNode.BentengNode(config.toString().trim());
            while (!cek(TokenType.KURUNG_KURAWAL_TUTUP) && !selesai()) {
                benteng.isiKeamanan.add(uraiPernyataanBenteng());
            }
            wajib(TokenType.KURUNG_KURAWAL_TUTUP, "Diharapkan '}' untuk menutup blok @benteng");
            return benteng;
        }

        // Pengubahan nilai variabel langsung: nama = nilai
        if (cek(TokenType.IDENTITAS) && intipToken(1).jenis == TokenType.SAMA_DENGAN) {
            Token ident = maju();
            maju(); // lewati '='
            return new ASTNode.UbahNilaiNode(ident.nilai, uraiEkspresi());
        }

        // Pengubahan elemen indeks daftar (daftar[i] = nilai) atau pernyataan aliran data / fungsi
        int barisAwal = saatIni().baris;
        ASTNode.Expr expr = uraiEkspresi();

        if (expr instanceof ASTNode.AksesIndeksExpr akses
                && akses.target instanceof ASTNode.VariabelExpr var
                && cocok(TokenType.SAMA_DENGAN)) {
            return new ASTNode.UbahIndeksNode(var.nama, akses.indeks, uraiEkspresi());
        }

        if (expr instanceof ASTNode.PanggilFungsiExpr || expr instanceof ASTNode.AlirDataExpr) {
            return new ASTNode.EkspresiStmtNode(expr);
        }

        throw new RuntimeException("Error Sintaks Nusa [Baris " + barisAwal + "]: Pernyataan tidak valid");
    }

    private ASTNode uraiPernyataanBenteng() {
        if (cocok(TokenType.MUSNAH)) {
            Token target = wajib(TokenType.IDENTITAS, "Diharapkan nama variabel setelah '!~'");
            return new ASTNode.MusnahNode(target.nilai);
        }

        if (cek(TokenType.IDENTITAS)) {
            Token nama = maju();

            if (cocok(TokenType.IKAT_SEKALI)) {
                String sumber = uraiEkspresiBenteng();
                return new ASTNode.IkatSekaliNode(nama.nilai, sumber);
            }

            if (cocok(TokenType.ALIR_SANDI)) {
                List<String> jalur = new ArrayList<>();
                jalur.add(uraiEkspresiBenteng());
                while (cocok(TokenType.ALIR_SANDI)) {
                    jalur.add(uraiEkspresiBenteng());
                }
                return new ASTNode.AlirSandiNode(nama.nilai, jalur);
            }
        }

        throw new RuntimeException("Error Keamanan Nusa [Baris " + saatIni().baris + "]: Instruksi tidak sah di dalam blok @benteng");
    }

    private String uraiEkspresiBenteng() {
        if (cocok(TokenType.TEKS)) return "\"" + sebelumnya().nilai + "\"";
        if (cocok(TokenType.ANGKA)) return sebelumnya().nilai;
        if (cocok(TokenType.IDENTITAS)) {
            String nama = sebelumnya().nilai;
            if (cocok(TokenType.KURUNG_BUKA)) {
                StringBuilder arg = new StringBuilder();
                while (!cek(TokenType.KURUNG_TUTUP) && !selesai()) {
                    arg.append(maju().nilai);
                }
                wajib(TokenType.KURUNG_TUTUP, "Diharapkan ')' pada pemanggilan fungsi sandi");
                return nama + "(" + arg + ")";
            }
            return nama;
        }
        throw new RuntimeException("Error Keamanan Nusa [Baris " + saatIni().baris + "]: Ekspresi sandi tidak valid");
    }

    // === HIERARKI EKSPRESI ===
    private ASTNode.Expr uraiEkspresi() {
        return uraiAlirData();
    }

    private ASTNode.Expr uraiAlirData() {
        ASTNode.Expr kiri = uraiLogikaAtau();
        while (cocok(TokenType.ALIR_DATA)) {
            String namaTujuan;
            if (cocok(TokenType.CETAK)) {
                namaTujuan = "cetak";
            } else {
                Token ident = wajib(TokenType.IDENTITAS, "Diharapkan nama fungsi atau 'cetak' setelah '=>'");
                namaTujuan = ident.nilai;
            }
            List<ASTNode.Expr> argsTambahan = new ArrayList<>();
            if (cocok(TokenType.KURUNG_BUKA)) {
                argsTambahan = uraiArgumen();
            }
            kiri = new ASTNode.AlirDataExpr(kiri, namaTujuan, argsTambahan);
        }
        return kiri;
    }

    private ASTNode.Expr uraiLogikaAtau() {
        ASTNode.Expr kiri = uraiLogikaDan();
        while (cocok(TokenType.ATAU)) {
            String op = sebelumnya().nilai;
            kiri = new ASTNode.BinerExpr(kiri, op, uraiLogikaDan());
        }
        return kiri;
    }

    private ASTNode.Expr uraiLogikaDan() {
        ASTNode.Expr kiri = uraiPerbandingan();
        while (cocok(TokenType.DAN)) {
            String op = sebelumnya().nilai;
            kiri = new ASTNode.BinerExpr(kiri, op, uraiPerbandingan());
        }
        return kiri;
    }

    private ASTNode.Expr uraiPerbandingan() {
        ASTNode.Expr kiri = uraiPenjumlahan();
        while (cocok(TokenType.SAMA_SAMA, TokenType.TIDAK_SAMA, TokenType.LEBIH_BESAR, TokenType.LEBIH_KECIL, TokenType.LEBIH_BESAR_SAMA, TokenType.LEBIH_KECIL_SAMA)) {
            String op = sebelumnya().nilai;
            kiri = new ASTNode.BinerExpr(kiri, op, uraiPenjumlahan());
        }
        return kiri;
    }

    private ASTNode.Expr uraiPenjumlahan() {
        ASTNode.Expr kiri = uraiPerkalian();
        while (cocok(TokenType.TAMBAH, TokenType.KURANG)) {
            String op = sebelumnya().nilai;
            kiri = new ASTNode.BinerExpr(kiri, op, uraiPerkalian());
        }
        return kiri;
    }

    private ASTNode.Expr uraiPerkalian() {
        ASTNode.Expr kiri = uraiPostfix();
        while (cocok(TokenType.KALI_OP, TokenType.BAGI, TokenType.MODULO)) {
            String op = sebelumnya().nilai;
            kiri = new ASTNode.BinerExpr(kiri, op, uraiPostfix());
        }
        return kiri;
    }

    private ASTNode.Expr uraiPostfix() {
        ASTNode.Expr expr = uraiPrimer();
        while (cocok(TokenType.KURUNG_SIKU_BUKA)) {
            ASTNode.Expr indeks = uraiEkspresi();
            wajib(TokenType.KURUNG_SIKU_TUTUP, "Diharapkan ']' setelah indeks daftar");
            expr = new ASTNode.AksesIndeksExpr(expr, indeks);
        }
        return expr;
    }

    private ASTNode.Expr uraiPrimer() {
        if (cocok(TokenType.KURUNG_KURAWAL_BUKA)) {
            throw new RuntimeException("Error Sintaks Nusa [Baris " + sebelumnya().baris + "]: Gunakan '[' dan ']' untuk membuat daftar");
        }
        if (cocok(TokenType.KURUNG_SIKU_BUKA)) {
            List<ASTNode.Expr> elemen = new ArrayList<>();
            if (!cek(TokenType.KURUNG_SIKU_TUTUP)) {
                do {
                    elemen.add(uraiEkspresi());
                } while (cocok(TokenType.KOMA));
            }
            wajib(TokenType.KURUNG_SIKU_TUTUP, "Diharapkan ']' untuk menutup daftar");
            return new ASTNode.DaftarExpr(elemen);
        }
        if (cocok(TokenType.KURANG)) {
            return new ASTNode.BinerExpr(new ASTNode.LiteralExpr(0.0), "-", uraiPostfix());
        }
        if (cocok(TokenType.ANGKA)) {
            return new ASTNode.LiteralExpr(Double.parseDouble(sebelumnya().nilai));
        }
        if (cocok(TokenType.TEKS)) {
            return new ASTNode.LiteralExpr(sebelumnya().nilai);
        }
        if (cocok(TokenType.BENAR)) {
            return new ASTNode.LiteralExpr(true);
        }
        if (cocok(TokenType.SALAH)) {
            return new ASTNode.LiteralExpr(false);
        }
        if (cocok(TokenType.KURUNG_BUKA)) {
            ASTNode.Expr dalam = uraiEkspresi();
            wajib(TokenType.KURUNG_TUTUP, "Diharapkan ')' untuk menutup ekspresi");
            return dalam;
        }
        if (cocok(TokenType.IDENTITAS)) {
            String nama = sebelumnya().nilai;
            if (cocok(TokenType.KURUNG_BUKA)) {
                List<ASTNode.Expr> args = uraiArgumen();
                return new ASTNode.PanggilFungsiExpr(nama, args);
            }
            return new ASTNode.VariabelExpr(nama);
        }
        throw new RuntimeException("Error Sintaks Nusa [Baris " + saatIni().baris + "]: Ekspresi tidak valid '" + saatIni().nilai + "'");
    }

    private List<ASTNode.Expr> uraiArgumen() {
        List<ASTNode.Expr> args = new ArrayList<>();
        if (!cek(TokenType.KURUNG_TUTUP)) {
            do {
                args.add(uraiEkspresi());
            } while (cocok(TokenType.KOMA));
        }
        wajib(TokenType.KURUNG_TUTUP, "Diharapkan ')' setelah argumen fungsi");
        return args;
    }

    private boolean cocok(TokenType... jenisList) {
        for (TokenType j : jenisList) {
            if (cek(j)) {
                maju();
                return true;
            }
        }
        return false;
    }

    private Token wajib(TokenType jenis, String pesanError) {
        if (cek(jenis)) return maju();
        throw new RuntimeException("Error Sintaks Nusa [Baris " + saatIni().baris + "]: " + pesanError);
    }

    private boolean cek(TokenType jenis) {
        return !selesai() && saatIni().jenis == jenis;
    }

    private Token maju() {
        if (!selesai()) indeks++;
        return sebelumnya();
    }

    private boolean selesai() {
        return saatIni().jenis == TokenType.EOF;
    }

    private Token saatIni() {
        return tokens.get(indeks);
    }

    private Token intipToken(int jarak) {
        int pos = indeks + jarak;
        return pos < tokens.size() ? tokens.get(pos) : tokens.get(tokens.size() - 1);
    }

    private Token sebelumnya() {
        return tokens.get(indeks - 1);
    }
}
