package nusa;

import java.util.ArrayList;
import java.util.List;

public class Lexer {
    private final String sumber;
    private int posisi = 0;
    private int baris = 1;

    public Lexer(String sumber) {
        this.sumber = sumber;
    }

    public List<Token> pindaiToken() {
        List<Token> daftarToken = new ArrayList<>();

        while (posisi < sumber.length()) {
            char c = sumber.charAt(posisi);

            if (c == ' ' || c == '\r' || c == '\t') {
                posisi++;
            } else if (c == '\n') {
                baris++;
                posisi++;
            } else if (c == '/' && intip(1) == '/') {
                while (posisi < sumber.length() && sumber.charAt(posisi) != '\n') {
                    posisi++;
                }
            } else if (c == '<') {
                if (sumber.startsWith("<nusa>", posisi)) {
                    daftarToken.add(new Token(TokenType.TAG_BUKA_NUSA, "<nusa>", baris));
                    posisi += 6;
                } else if (sumber.startsWith("</nusa>", posisi)) {
                    daftarToken.add(new Token(TokenType.TAG_TUTUP_NUSA, "</nusa>", baris));
                    posisi += 7;
                } else if (intip(1) == '=') {
                    daftarToken.add(new Token(TokenType.LEBIH_KECIL_SAMA, "<=", baris));
                    posisi += 2;
                } else {
                    daftarToken.add(new Token(TokenType.LEBIH_KECIL, "<", baris));
                    posisi++;
                }
            } else if (c == '>' && intip(1) == '=') {
                daftarToken.add(new Token(TokenType.LEBIH_BESAR_SAMA, ">=", baris));
                posisi += 2;
            } else if (c == '=' && intip(1) == '=') {
                daftarToken.add(new Token(TokenType.SAMA_SAMA, "==", baris));
                posisi += 2;
            } else if (c == '!' && intip(1) == '=') {
                daftarToken.add(new Token(TokenType.TIDAK_SAMA, "!=", baris));
                posisi += 2;
            } else if (c == ':' && intip(1) == ':') {
                daftarToken.add(new Token(TokenType.IKAT_SEKALI, "::", baris));
                posisi += 2;
            } else if (c == '~' && intip(1) == '>') {
                daftarToken.add(new Token(TokenType.ALIR_SANDI, "~>", baris));
                posisi += 2;
            } else if (c == '!' && intip(1) == '~') {
                daftarToken.add(new Token(TokenType.MUSNAH, "!~", baris));
                posisi += 2;
            } else if (c == '=' && intip(1) == '>') {
                daftarToken.add(new Token(TokenType.ALIR_DATA, "=>", baris));
                posisi += 2;
            } else if (c == '@') {
                posisi++;
                String nama = bacaKata();
                if (nama.equals("benteng")) {
                    daftarToken.add(new Token(TokenType.BENTENG, "@benteng", baris));
                } else {
                    throw new RuntimeException("Error Leksikal [Baris " + baris + "]: Anotasi @" + nama + " tidak dikenal");
                }
            } else if (c == '#') {
                posisi++;
                String cap = "#" + bacaKata();
                daftarToken.add(new Token(TokenType.KAPABILITAS, cap, baris));
            } else if (c == '"') {
                posisi++;
                StringBuilder sb = new StringBuilder();
                while (posisi < sumber.length() && sumber.charAt(posisi) != '"') {
                    char karakter = sumber.charAt(posisi);
                    if (karakter == '\\' && posisi + 1 < sumber.length()) {
                        char berikutnya = sumber.charAt(posisi + 1);
                        switch (berikutnya) {
                            case '"' -> sb.append('"');
                            case 'n' -> sb.append('\n');
                            case 'r' -> sb.append('\r');
                            case 't' -> sb.append('\t');
                            case '\\' -> sb.append('\\');
                            default -> sb.append(berikutnya);
                        }
                        posisi += 2;
                    } else {
                        if (karakter == '\n') baris++;
                        sb.append(karakter);
                        posisi++;
                    }
                }
                if (posisi >= sumber.length()) {
                    throw new RuntimeException("Error Leksikal [Baris " + baris + "]: Tanda kutip teks belum ditutup");
                }
                posisi++;
                daftarToken.add(new Token(TokenType.TEKS, sb.toString(), baris));
            } else if (Character.isDigit(c)) {
                StringBuilder sb = new StringBuilder();
                while (posisi < sumber.length() && Character.isDigit(sumber.charAt(posisi))) {
                    sb.append(sumber.charAt(posisi++));
                }
                if (posisi < sumber.length() && sumber.charAt(posisi) == '.' && Character.isDigit(intip(1))) {
                    sb.append(sumber.charAt(posisi++));
                    while (posisi < sumber.length() && Character.isDigit(sumber.charAt(posisi))) {
                        sb.append(sumber.charAt(posisi++));
                    }
                }
                daftarToken.add(new Token(TokenType.ANGKA, sb.toString(), baris));
            } else if (Character.isLetter(c) || c == '_') {
                String kata = bacaKata();
                TokenType jenis = switch (kata) {
                    case "tetap" -> TokenType.TETAP;
                    case "ubah" -> TokenType.UBAH;
                    case "cetak" -> TokenType.CETAK;
                    case "fungsi" -> TokenType.FUNGSI;
                    case "balas" -> TokenType.BALAS;
                    case "jika" -> TokenType.JIKA;
                    case "lainnya" -> TokenType.LAINNYA;
                    case "ulang" -> TokenType.ULANG;
                    case "kali" -> TokenType.KALI_KATA;
                    case "benar" -> TokenType.BENAR;
                    case "salah" -> TokenType.SALAH;
                    case "kosong" -> TokenType.KOSONG;
                    case "dan" -> TokenType.DAN;
                    case "atau" -> TokenType.ATAU;
                    case "coba" -> TokenType.COBA;
                    case "tangkap" -> TokenType.TANGKAP;
                    case "impor" -> TokenType.IMPOR;
                    default -> TokenType.IDENTITAS;
                };
                daftarToken.add(new Token(jenis, kata, baris));
            } else {
                TokenType simbol = switch (c) {
                    case '{' -> TokenType.KURUNG_KURAWAL_BUKA;
                    case '}' -> TokenType.KURUNG_KURAWAL_TUTUP;
                    case '(' -> TokenType.KURUNG_BUKA;
                    case ')' -> TokenType.KURUNG_TUTUP;
                    case '[' -> TokenType.KURUNG_SIKU_BUKA;
                    case ']' -> TokenType.KURUNG_SIKU_TUTUP;
                    case ':' -> TokenType.TITIK_DUA;
                    case '.' -> TokenType.TITIK;
                    case '=' -> TokenType.SAMA_DENGAN;
                    case ',' -> TokenType.KOMA;
                    case '+' -> TokenType.TAMBAH;
                    case '-' -> TokenType.KURANG;
                    case '*' -> TokenType.KALI_OP;
                    case '/' -> TokenType.BAGI;
                    case '%' -> TokenType.MODULO;
                    case '>' -> TokenType.LEBIH_BESAR;
                    default -> throw new RuntimeException("Error Leksikal [Baris " + baris + "]: Karakter asing '" + c + "'");
                };
                daftarToken.add(new Token(simbol, String.valueOf(c), baris));
                posisi++;
            }
        }

        daftarToken.add(new Token(TokenType.EOF, "EOF", baris));
        return daftarToken;
    }

    private char intip(int jarak) {
        return (posisi + jarak < sumber.length()) ? sumber.charAt(posisi + jarak) : '\0';
    }

    private String bacaKata() {
        StringBuilder sb = new StringBuilder();
        while (posisi < sumber.length() && (Character.isLetterOrDigit(sumber.charAt(posisi)) || sumber.charAt(posisi) == '_')) {
            sb.append(sumber.charAt(posisi++));
        }
        return sb.toString();
    }
}
