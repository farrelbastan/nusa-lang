package nusa;

public class Token {
    public final TokenType jenis;
    public final String nilai;
    public final int baris;

    public Token(TokenType jenis, String nilai, int baris) {
        this.jenis = jenis;
        this.nilai = nilai;
        this.baris = baris;
    }

    @Override
    public String toString() {
        return "[" + jenis + ": '" + nilai + "' | Baris " + baris + "]";
    }
}
